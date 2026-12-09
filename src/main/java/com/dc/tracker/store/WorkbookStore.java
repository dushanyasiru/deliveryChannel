package com.dc.tracker.store;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.FileTime;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeFormatterBuilder;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;

import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.DataValidation;
import org.apache.poi.ss.usermodel.DataValidationHelper;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.FormulaEvaluator;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.ss.util.CellRangeAddressList;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.dc.tracker.model.Activity;
import com.dc.tracker.model.Priority;
import com.dc.tracker.model.Project;
import com.dc.tracker.model.Status;
import com.dc.tracker.model.Systems;

import jakarta.annotation.PostConstruct;

/**
 * The data store: an Excel workbook with "Projects", "Activities" and "Systems" sheets.
 *
 * Rows are cached in memory and re-read whenever the file's modified time changes,
 * so edits made directly in Excel show up on the next request. Every change made
 * through the app rewrites the whole workbook (temp file + move, previous version
 * kept as .bak). Columns are found by header name, so they can be reordered in Excel.
 */
@Component
public class WorkbookStore {

    private static final Logger log = LoggerFactory.getLogger(WorkbookStore.class);

    private static final String PROJECTS_SHEET = "Projects";
    private static final String ACTIVITIES_SHEET = "Activities";
    private static final String SYSTEMS_SHEET = "Systems";
    private static final int MAX_SYSTEM_NAME = 40;

    private static final String[] PROJECT_HEADERS = {
            "ID", "System", "Project", "About", "Status", "Priority", "Start Date", "Target Date",
            "Pending Reason", "Next Action", "Last Update", "Remarks", "Updated At", "Updated By"};
    private static final int[] PROJECT_WIDTHS = {10, 14, 32, 50, 12, 11, 13, 13, 30, 36, 40, 30, 17, 12};

    private static final String[] ACTIVITY_HEADERS = {"ID", "Date", "System", "Activity", "Project", "Notes"};
    private static final int[] ACTIVITY_WIDTHS = {10, 13, 14, 40, 32, 40};

    /** Rows that get the dropdown lists in Excel. */
    private static final int VALIDATION_ROWS = 1000;

    /** Text dates accepted when someone types a date as text in Excel. */
    private static final List<DateTimeFormatter> TEXT_DATES = List.of(
            DateTimeFormatter.ISO_LOCAL_DATE,
            new DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern("d-MMM-yyyy").toFormatter(Locale.ENGLISH),
            new DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern("d MMM yyyy").toFormatter(Locale.ENGLISH),
            DateTimeFormatter.ofPattern("d/M/yyyy"));

    private final DataFormatter formatter = new DataFormatter();
    private final Path file;
    private final Path backup;
    private final Path temp;

    private List<Project> projects = List.of();
    private List<Activity> activities = List.of();
    private List<String> systems = Systems.DEFAULTS;
    private FileTime loadedVersion;

    public WorkbookStore(@Value("${app.workbook}") String workbook) {
        this.file = Path.of(workbook).toAbsolutePath().normalize();
        this.backup = file.resolveSibling(file.getFileName() + ".bak");
        this.temp = file.resolveSibling(file.getFileName() + ".tmp");
    }

    @PostConstruct
    synchronized void init() throws IOException {
        Files.createDirectories(file.getParent());
        if (Files.notExists(file)) {
            commit(SampleData.projects(), SampleData.activities(), Systems.DEFAULTS);
            log.info("Created workbook with sample data: {}", file);
        }
        refresh();
        log.info("Using workbook {} ({} projects, {} activities)", file, projects.size(), activities.size());
    }

    public String fileName() {
        return file.getFileName().toString();
    }

    // ---------- queries ----------

    public synchronized List<Project> projects() {
        refresh();
        return projects;
    }

    public synchronized List<Activity> activities() {
        refresh();
        return activities;
    }

    public synchronized List<String> systems() {
        refresh();
        return systems;
    }

    /** Case-insensitive match to a configured system's name; null if unknown. */
    public synchronized String canonicalSystem(String text) {
        refresh();
        return canonical(systems, text);
    }

    public synchronized Optional<Project> findProject(String id) {
        refresh();
        return projects.stream().filter(p -> p.id().equals(id)).findFirst();
    }

    public synchronized Optional<Activity> findActivity(String id) {
        refresh();
        return activities.stream().filter(a -> a.id().equals(id)).findFirst();
    }

    // ---------- changes ----------

    /** Insert, or replace the project with the same id. Renaming keeps its activities linked. */
    public synchronized Project saveProject(Project project) {
        refresh();
        List<Project> ps = new ArrayList<>(projects);
        List<Activity> as = activities;
        int i = indexOf(ps, p -> p.id().equals(project.id()));
        if (i >= 0) {
            String oldName = ps.get(i).name();
            ps.set(i, project);
            if (!oldName.equals(project.name()) && !hasProjectNamed(ps, oldName)) {
                as = relink(as, oldName, project.name());
            }
        } else {
            ps.add(project);
        }
        commit(ps, as, systems);
        return project;
    }

    /** Delete a project; its activities stay but are unlinked. */
    public synchronized boolean deleteProject(String id) {
        refresh();
        List<Project> ps = new ArrayList<>(projects);
        int i = indexOf(ps, p -> p.id().equals(id));
        if (i < 0) return false;
        Project removed = ps.remove(i);
        List<Activity> as = hasProjectNamed(ps, removed.name()) ? activities : relink(activities, removed.name(), "");
        commit(ps, as, systems);
        return true;
    }

    public synchronized Activity saveActivity(Activity activity) {
        refresh();
        List<Activity> as = new ArrayList<>(activities);
        int i = indexOf(as, a -> a.id().equals(activity.id()));
        if (i >= 0) {
            as.set(i, activity);
        } else {
            as.add(activity);
        }
        commit(projects, as, systems);
        return activity;
    }

    public synchronized boolean deleteActivity(String id) {
        refresh();
        List<Activity> as = new ArrayList<>(activities);
        if (!as.removeIf(a -> a.id().equals(id))) return false;
        commit(projects, as, systems);
        return true;
    }

    /** Add a system (kept ahead of "Others", which stays last). Returns the stored name. */
    public synchronized String addSystem(String name) {
        refresh();
        String n = name == null ? "" : name.trim().replaceAll("\\s+", " ");
        if (n.isEmpty()) throw new SystemException(400, "Enter a system name");
        if (n.length() > MAX_SYSTEM_NAME) {
            throw new SystemException(400, "System name is too long (max " + MAX_SYSTEM_NAME + " characters)");
        }
        if (!Systems.isValidName(n)) throw new SystemException(400, Systems.NAME_RULE);
        if (canonical(systems, n) != null) throw new SystemException(409, "System \"" + n + "\" already exists");
        List<String> list = new ArrayList<>(systems);
        int others = list.indexOf(Systems.OTHERS);
        list.add(others >= 0 ? others : list.size(), n);
        commit(projects, activities, list);
        return n;
    }

    /** Remove a system. Refused while projects or activities still use it. */
    public synchronized void removeSystem(String name) {
        refresh();
        String s = canonical(systems, name);
        if (s == null) throw new SystemException(404, "System not found - it may have been removed");
        if (s.equals(Systems.OTHERS)) {
            throw new SystemException(400, "\"Others\" is the fallback system and cannot be removed");
        }
        long ps = projects.stream().filter(p -> p.system().equals(s)).count();
        long as = activities.stream().filter(a -> a.system().equals(s)).count();
        if (ps > 0 || as > 0) {
            throw new SystemException(409, "Cannot remove \"" + s + "\": it is used by " + ps + " project"
                    + (ps == 1 ? "" : "s") + " and " + as + " activit" + (as == 1 ? "y" : "ies")
                    + ". Move or delete them first.");
        }
        List<String> list = new ArrayList<>(systems);
        list.remove(s);
        commit(projects, activities, list);
    }

    private static String canonical(List<String> list, String text) {
        if (text == null) return null;
        for (String s : list) {
            if (s.equalsIgnoreCase(text.trim())) return s;
        }
        return null;
    }

    public static String newId() {
        return UUID.randomUUID().toString().substring(0, 8);
    }

    private static <T> int indexOf(List<T> list, Predicate<T> match) {
        for (int i = 0; i < list.size(); i++) {
            if (match.test(list.get(i))) return i;
        }
        return -1;
    }

    private static boolean hasProjectNamed(List<Project> ps, String name) {
        return ps.stream().anyMatch(p -> p.name().equalsIgnoreCase(name));
    }

    private static List<Activity> relink(List<Activity> as, String from, String to) {
        return as.stream().map(a -> a.project().equalsIgnoreCase(from) ? a.withProject(to) : a).toList();
    }

    // ---------- reading ----------

    /** Re-read the workbook if it changed on disk. On a read error keep the last good data. */
    private void refresh() {
        try {
            FileTime version = Files.getLastModifiedTime(file);
            if (version.equals(loadedVersion)) return;
            try (InputStream in = Files.newInputStream(file); Workbook wb = WorkbookFactory.create(in)) {
                FormulaEvaluator evaluator = wb.getCreationHelper().createFormulaEvaluator();
                systems = readSystems(wb.getSheet(SYSTEMS_SHEET));
                projects = readProjects(wb.getSheet(PROJECTS_SHEET), evaluator);
                activities = readActivities(wb.getSheet(ACTIVITIES_SHEET), evaluator);
            }
            loadedVersion = version;
        } catch (Exception e) {
            log.warn("Could not read {} - showing the last loaded data: {}", file, e.toString());
        }
    }

    /** The Systems sheet (one name per row). No sheet = default list. "Others" is always kept, last. */
    private List<String> readSystems(Sheet sheet) {
        if (sheet == null) return Systems.DEFAULTS;
        List<String> list = new ArrayList<>();
        for (int r = sheet.getFirstRowNum() + 1; r <= sheet.getLastRowNum(); r++) {
            Row row = sheet.getRow(r);
            Cell c = row == null ? null : row.getCell(0);
            String name = c == null ? "" : formatter.formatCellValue(c).trim();
            if (name.isEmpty()) continue;
            if (!Systems.isValidName(name) || name.length() > MAX_SYSTEM_NAME) {
                log.warn("Ignoring system name with unsupported characters in row {} of the Systems sheet", r + 1);
                continue;
            }
            if (canonical(list, name) == null && !name.equalsIgnoreCase(Systems.OTHERS)) {
                list.add(name);
            }
        }
        list.add(Systems.OTHERS);
        return List.copyOf(list);
    }

    private List<Project> readProjects(Sheet sheet, FormulaEvaluator ev) {
        List<Project> list = new ArrayList<>();
        if (sheet == null) return list;
        Map<String, Integer> cols = headerIndex(sheet);
        Set<String> ids = new HashSet<>();
        for (int r = sheet.getFirstRowNum() + 1; r <= sheet.getLastRowNum(); r++) {
            Row row = sheet.getRow(r);
            if (row == null) continue;
            RowReader in = new RowReader(row, cols, ev);
            String name = in.text("Project");
            if (name.isEmpty()) continue;
            list.add(new Project(
                    uniqueId(in.text("ID"), ids),
                    orDefault(canonical(systems, in.text("System")), Systems.OTHERS),
                    name,
                    in.text("About"),
                    orDefault(Status.fromLabel(in.text("Status")), Status.ONGOING),
                    orDefault(Priority.fromLabel(in.text("Priority")), Priority.MEDIUM),
                    in.date("Start Date"),
                    in.date("Target Date"),
                    in.text("Pending Reason"),
                    in.text("Next Action"),
                    in.text("Last Update"),
                    in.text("Remarks"),
                    in.dateTime("Updated At"),
                    in.text("Updated By")));
        }
        return List.copyOf(list);
    }

    private List<Activity> readActivities(Sheet sheet, FormulaEvaluator ev) {
        List<Activity> list = new ArrayList<>();
        if (sheet == null) return list;
        Map<String, Integer> cols = headerIndex(sheet);
        Set<String> ids = new HashSet<>();
        for (int r = sheet.getFirstRowNum() + 1; r <= sheet.getLastRowNum(); r++) {
            Row row = sheet.getRow(r);
            if (row == null) continue;
            RowReader in = new RowReader(row, cols, ev);
            String title = in.text("Activity");
            LocalDate date = in.date("Date");
            if (title.isEmpty() || date == null) continue;
            list.add(new Activity(
                    uniqueId(in.text("ID"), ids),
                    date,
                    orDefault(canonical(systems, in.text("System")), Systems.OTHERS),
                    title,
                    in.text("Project"),
                    in.text("Notes")));
        }
        return List.copyOf(list);
    }

    /** Rows typed in Excel may have no ID, or a copied one; give those a fresh ID. */
    private static String uniqueId(String id, Set<String> seen) {
        String result = id.isEmpty() || seen.contains(id) ? newId() : id;
        seen.add(result);
        return result;
    }

    private static <T> T orDefault(T value, T fallback) {
        return value != null ? value : fallback;
    }

    private Map<String, Integer> headerIndex(Sheet sheet) {
        Map<String, Integer> idx = new HashMap<>();
        Row header = sheet.getRow(sheet.getFirstRowNum());
        if (header == null) return idx;
        for (Cell c : header) {
            idx.put(formatter.formatCellValue(c).trim().toLowerCase(Locale.ROOT), c.getColumnIndex());
        }
        return idx;
    }

    /** Reads cells of one row by header name. */
    private final class RowReader {
        private final Row row;
        private final Map<String, Integer> cols;
        private final FormulaEvaluator ev;

        RowReader(Row row, Map<String, Integer> cols, FormulaEvaluator ev) {
            this.row = row;
            this.cols = cols;
            this.ev = ev;
        }

        private Cell cell(String header) {
            Integer i = cols.get(header.toLowerCase(Locale.ROOT));
            return i == null ? null : row.getCell(i);
        }

        String text(String header) {
            Cell c = cell(header);
            return c == null ? "" : formatter.formatCellValue(c, ev).trim();
        }

        LocalDateTime dateTime(String header) {
            Cell c = cell(header);
            if (c == null) return null;
            CellType type = c.getCellType() == CellType.FORMULA ? c.getCachedFormulaResultType() : c.getCellType();
            if (type == CellType.NUMERIC) return c.getLocalDateTimeCellValue();
            if (type == CellType.STRING) {
                LocalDate d = parseTextDate(c.getStringCellValue());
                return d == null ? null : d.atStartOfDay();
            }
            return null;
        }

        LocalDate date(String header) {
            LocalDateTime dt = dateTime(header);
            return dt == null ? null : dt.toLocalDate();
        }
    }

    private static LocalDate parseTextDate(String text) {
        String t = text.trim();
        if (t.isEmpty()) return null;
        for (DateTimeFormatter f : TEXT_DATES) {
            try {
                return LocalDate.parse(t, f);
            } catch (DateTimeParseException ignored) {
                // try the next format
            }
        }
        return null;
    }

    // ---------- writing ----------

    /** Write both sheets, then make them the cached data. */
    private void commit(List<Project> ps, List<Activity> as, List<String> sys) {
        try (XSSFWorkbook wb = new XSSFWorkbook()) {
            Styles st = new Styles(wb);
            writeProjects(wb, st, ps);
            writeActivities(wb, st, as);
            writeSystems(wb, st, sys);
            try (OutputStream out = Files.newOutputStream(temp)) {
                wb.write(out);
            }
        } catch (IOException e) {
            throw new UncheckedIOException("Could not write " + temp, e);
        }

        try {
            if (Files.exists(file)) Files.copy(file, backup, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            log.warn("Could not update backup {}: {}", backup, e.toString());
        }

        try {
            Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            // Typically Excel has the file open (Windows locks it).
            try {
                Files.deleteIfExists(temp);
            } catch (IOException ignored) {
                // leave the temp file; it is overwritten next time
            }
            throw new WorkbookLockedException(fileName(), e);
        }

        projects = List.copyOf(ps);
        activities = List.copyOf(as);
        systems = List.copyOf(sys);
        try {
            loadedVersion = Files.getLastModifiedTime(file);
        } catch (IOException e) {
            loadedVersion = null;
        }
    }

    private void writeProjects(XSSFWorkbook wb, Styles st, List<Project> ps) {
        Sheet sh = wb.createSheet(PROJECTS_SHEET);
        writeHeader(sh, st, PROJECT_HEADERS, PROJECT_WIDTHS);
        int r = 1;
        for (Project p : ps) {
            Row row = sh.createRow(r++);
            int c = 0;
            text(row, c++, p.id());
            text(row, c++, p.system());
            text(row, c++, p.name());
            text(row, c++, p.about());
            text(row, c++, p.status().label());
            text(row, c++, p.priority().label());
            date(row, c++, p.startDate(), st.date);
            date(row, c++, p.targetDate(), st.date);
            text(row, c++, p.pendingReason());
            text(row, c++, p.nextAction());
            text(row, c++, p.lastUpdate());
            text(row, c++, p.remarks());
            dateTime(row, c++, p.updatedAt(), st.dateTime);
            text(row, c, p.updatedBy());
        }
        systemDropdown(sh, column(PROJECT_HEADERS, "System"));
        dropdown(sh, column(PROJECT_HEADERS, "Status"), Arrays.stream(Status.values()).map(Status::label).toList());
        dropdown(sh, column(PROJECT_HEADERS, "Priority"), Arrays.stream(Priority.values()).map(Priority::label).toList());
    }

    private void writeActivities(XSSFWorkbook wb, Styles st, List<Activity> as) {
        Sheet sh = wb.createSheet(ACTIVITIES_SHEET);
        writeHeader(sh, st, ACTIVITY_HEADERS, ACTIVITY_WIDTHS);
        int r = 1;
        for (Activity a : as) {
            Row row = sh.createRow(r++);
            int c = 0;
            text(row, c++, a.id());
            date(row, c++, a.date(), st.date);
            text(row, c++, a.system());
            text(row, c++, a.title());
            text(row, c++, a.project());
            text(row, c, a.notes());
        }
        systemDropdown(sh, column(ACTIVITY_HEADERS, "System"));
    }

    private void writeSystems(XSSFWorkbook wb, Styles st, List<String> sys) {
        Sheet sh = wb.createSheet(SYSTEMS_SHEET);
        writeHeader(sh, st, new String[] {"System"}, new int[] {24});
        int r = 1;
        for (String name : sys) {
            text(sh.createRow(r++), 0, name);
        }
    }

    /** Dropdown fed by the Systems sheet, so Excel's list follows the systems managed in the app. */
    private static void systemDropdown(Sheet sh, int col) {
        DataValidationHelper helper = sh.getDataValidationHelper();
        DataValidation v = helper.createValidation(
                helper.createFormulaListConstraint(SYSTEMS_SHEET + "!$A$2:$A$" + (VALIDATION_ROWS + 1)),
                new CellRangeAddressList(1, VALIDATION_ROWS, col, col));
        v.setSuppressDropDownArrow(true);
        v.setShowErrorBox(true);
        v.createErrorBox("Invalid value", "Pick a system from the list (managed in the app).");
        sh.addValidationData(v);
    }

    private static void writeHeader(Sheet sh, Styles st, String[] headers, int[] widths) {
        Row row = sh.createRow(0);
        for (int i = 0; i < headers.length; i++) {
            Cell c = row.createCell(i);
            c.setCellValue(headers[i]);
            c.setCellStyle(st.header);
            sh.setColumnWidth(i, widths[i] * 256);
        }
        sh.createFreezePane(0, 1);
        sh.setAutoFilter(new CellRangeAddress(0, 0, 0, headers.length - 1));
    }

    private static void dropdown(Sheet sh, int col, List<String> values) {
        DataValidationHelper helper = sh.getDataValidationHelper();
        DataValidation v = helper.createValidation(
                helper.createExplicitListConstraint(values.toArray(String[]::new)),
                new CellRangeAddressList(1, VALIDATION_ROWS, col, col));
        v.setSuppressDropDownArrow(true); // XSSF: true = show the arrow
        v.setShowErrorBox(true);
        v.createErrorBox("Invalid value", "Pick a value from the list.");
        sh.addValidationData(v);
    }

    private static int column(String[] headers, String name) {
        return Arrays.asList(headers).indexOf(name);
    }

    private static void text(Row row, int col, String value) {
        if (value != null && !value.isEmpty()) row.createCell(col).setCellValue(value);
    }

    private static void date(Row row, int col, LocalDate value, CellStyle style) {
        if (value == null) return;
        Cell c = row.createCell(col);
        c.setCellValue(value);
        c.setCellStyle(style);
    }

    private static void dateTime(Row row, int col, LocalDateTime value, CellStyle style) {
        if (value == null) return;
        Cell c = row.createCell(col);
        c.setCellValue(value);
        c.setCellStyle(style);
    }

    private static final class Styles {
        final CellStyle header;
        final CellStyle date;
        final CellStyle dateTime;

        Styles(XSSFWorkbook wb) {
            Font bold = wb.createFont();
            bold.setBold(true);
            bold.setColor(IndexedColors.WHITE.getIndex());
            header = wb.createCellStyle();
            header.setFont(bold);
            header.setFillForegroundColor(IndexedColors.GREY_80_PERCENT.getIndex());
            header.setFillPattern(FillPatternType.SOLID_FOREGROUND);

            short dateFormat = wb.createDataFormat().getFormat("dd-mmm-yyyy");
            date = wb.createCellStyle();
            date.setDataFormat(dateFormat);

            short dateTimeFormat = wb.createDataFormat().getFormat("dd-mmm-yyyy hh:mm");
            dateTime = wb.createCellStyle();
            dateTime.setDataFormat(dateTimeFormat);
        }
    }
}
