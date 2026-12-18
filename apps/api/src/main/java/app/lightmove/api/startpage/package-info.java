/** <b>Start page</b>: where a member lands after sign-in, answered to core through StartPageLookup. */
@ApplicationModule(allowedDependencies = {
        "dashboard :: api",
        "project :: api"
})
package app.lightmove.api.startpage;

import org.springframework.modulith.ApplicationModule;
