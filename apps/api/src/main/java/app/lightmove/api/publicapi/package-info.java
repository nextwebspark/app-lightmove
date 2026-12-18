@ApplicationModule(allowedDependencies = {
        "candidate :: api",
        "customcolumn :: api",
        "pairing :: api",
        "project :: api",
        "task :: api",
        "triagecompany :: api",
        "universe :: api"
})
package app.lightmove.api.publicapi;

import org.springframework.modulith.ApplicationModule;
