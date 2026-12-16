/** <b>Confidential reports</b> (docs/confidential-reports.md): drafted from a candidate's record and calls. */
@ApplicationModule(allowedDependencies = {
        "billing :: api",
        "candidate :: api",
        "notetaker :: api",
        "position :: api",
        "project :: api",
        "workspace :: api"
})
package app.lightmove.api.confidentialreport;

import org.springframework.modulith.ApplicationModule;
