package app.lightmove.api.confidentialreport.model;

import app.lightmove.api.core.security.model.User;

/** Who prepared the report and how the client reaches them; each but the name may be missing. */
public record ReportConsultant(String name, String title, String email, String phone) {

    public static ReportConsultant of(User user) {
        return new ReportConsultant(user.getFullName(), user.getTitle(), user.getEmail(), user.getPhone());
    }
}
