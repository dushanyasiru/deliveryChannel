package com.dc.tracker.store;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import com.dc.tracker.model.Activity;
import com.dc.tracker.model.Priority;
import com.dc.tracker.model.Project;
import com.dc.tracker.model.Status;

/**
 * Rows written to a new workbook on first run so the dashboard isn't empty.
 * Dates are relative to the day the workbook is created. Delete them from the
 * app (editor login) or in Excel once real projects are entered.
 */
final class SampleData {

    private SampleData() {
    }

    static List<Project> projects() {
        return List.of(
                project("Main Switch", "Agent Deployment", "Deploy monitoring agents on all Main Switch nodes.",
                        Status.PENDING, Priority.HIGH, -40, 10, "Performance verification",
                        "Run load test with agents enabled", "Agents installed on 6 of 8 nodes.", ""),
                project("Main Switch", "HSM Firmware Upgrade", "Upgrade HSM firmware to the vendor-supported release.",
                        Status.ONGOING, Priority.CRITICAL, -20, 15, "",
                        "Upgrade standby HSM", "Firmware validated in UAT.", "Change request approved."),
                project("Main Switch", "TLS 1.3 Enablement", "Enable TLS 1.3 on all external Main Switch endpoints.",
                        Status.COMPLETED, Priority.MEDIUM, -60, -5, "",
                        "", "Enabled in production; no client issues reported.", ""),
                project("WePay", "CPU Utilization Investigation",
                        "Investigate high CPU utilization on WePay application servers during peak hours.",
                        Status.PENDING, Priority.CRITICAL, -14, 7, "Vendor feedback required",
                        "Follow up with vendor on thread dump analysis", "Thread dumps shared with vendor.", ""),
                project("WePay", "Enable Log Masking", "Mask card and customer data in WePay application logs.",
                        Status.ONGOING, Priority.HIGH, -10, 6, "",
                        "Enable log masking in production", "Masking rules verified in UAT.", ""),
                project("WePay", "DB Index Optimisation", "Tune slow transaction-history queries.",
                        Status.COMPLETED, Priority.MEDIUM, -45, -12, "",
                        "", "Query time reduced from 4s to 300ms.", ""),
                project("Prime", "Prime Card Tokenisation", "Introduce tokenisation for stored Prime card numbers.",
                        Status.ONGOING, Priority.HIGH, -30, 30, "",
                        "Complete integration testing", "Token vault connected in UAT.", ""),
                project("Prime", "Reconciliation Report Fix", "Fix mismatched totals in the daily reconciliation report.",
                        Status.COMPLETED, Priority.LOW, -25, -8, "",
                        "", "Fix deployed and verified by Finance.", ""),
                project("Google Pay", "Google Pay Token Refresh", "Automate token refresh for Google Pay provisioning.",
                        Status.ONGOING, Priority.MEDIUM, -12, 25, "",
                        "Code review of refresh job", "Refresh job developed.", ""),
                project("Capex", "Server Hardware Refresh", "Replace end-of-life application servers under the Capex plan.",
                        Status.PENDING, Priority.MEDIUM, -50, 40, "Awaiting procurement approval",
                        "Follow up with procurement", "Quotation submitted.", ""),
                project("Check-Deposit", "Cheque Image Quality Check",
                        "Add automated image quality validation for mobile cheque deposits.",
                        Status.ONGOING, Priority.LOW, -8, 35, "",
                        "Finalise quality thresholds with Operations", "Prototype ready.", ""),
                project("API-Server", "VA Fix Deployment", "Remediate findings from the latest vulnerability assessment.",
                        Status.ONGOING, Priority.CRITICAL, -15, -1, "",
                        "Deploy VA fixes to production", "Fixes deployed to UAT, retest passed.", ""),
                project("API-Server", "Rate Limiting", "Introduce per-client rate limits on public APIs.",
                        Status.COMPLETED, Priority.HIGH, -70, -20, "",
                        "", "Live for all partners.", ""),
                project("Others", "DR Drill Q4", "Quarterly disaster recovery drill for delivery channel systems.",
                        Status.PENDING, Priority.HIGH, -5, 20, "DR site network change pending",
                        "Confirm network change window", "Runbook updated.", ""),
                project("Others", "Monitoring Dashboard Revamp", "Consolidate Grafana dashboards for all channels.",
                        Status.COMPLETED, Priority.LOW, -35, -2, "",
                        "", "New dashboards shared with the team.", ""));
    }

    static List<Activity> activities() {
        return List.of(
                activity(1, "WePay", "Enable Log Masking", "Enable Log Masking", "Production change window 10 PM."),
                activity(4, "API-Server", "VA Fix Deployment", "VA Fix Deployment", ""),
                activity(5, "Main Switch", "Load test with monitoring agents", "Agent Deployment", ""),
                activity(9, "Prime", "Tokenisation integration test sign-off", "Prime Card Tokenisation", ""),
                activity(12, "Others", "DR drill network change window", "DR Drill Q4", ""),
                activity(20, "Capex", "Procurement committee meeting", "Server Hardware Refresh", ""),
                activity(-3, "Main Switch", "TLS 1.3 post-implementation review", "TLS 1.3 Enablement", ""));
    }

    private static Project project(String system, String name, String about, Status status, Priority priority,
                                   int startOffset, int targetOffset, String pendingReason,
                                   String nextAction, String lastUpdate, String remarks) {
        LocalDate today = LocalDate.now();
        return new Project(WorkbookStore.newId(), system, name, about, status, priority,
                today.plusDays(startOffset), today.plusDays(targetOffset), pendingReason,
                nextAction, lastUpdate, remarks, LocalDateTime.now().withNano(0), "system");
    }

    private static Activity activity(int dayOffset, String system, String title, String project, String notes) {
        return new Activity(WorkbookStore.newId(), LocalDate.now().plusDays(dayOffset), system, title, project, notes);
    }
}
