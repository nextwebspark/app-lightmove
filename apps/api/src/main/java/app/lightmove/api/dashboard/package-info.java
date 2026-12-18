/** <b>Custom dashboards</b> (docs/custom-dashboards.md): charts over report, candidate and project reads. */
@ApplicationModule(allowedDependencies = {
        "candidate :: api",
        "project :: api",
        "report :: api"
})
package app.lightmove.api.dashboard;

import org.springframework.modulith.ApplicationModule;
