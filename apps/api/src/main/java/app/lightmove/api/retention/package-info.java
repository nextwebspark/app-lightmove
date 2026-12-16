@ApplicationModule(allowedDependencies = {
        "candidate :: api",
        "enrichment :: api",
        "outreach :: api",
        "workspace :: api"
})
package app.lightmove.api.retention;

import org.springframework.modulith.ApplicationModule;
