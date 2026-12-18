/** <b>Webhooks</b> (docs/webhooks.md): domain events recorded as deliveries to a workspace's endpoints. */
@ApplicationModule(allowedDependencies = {
        "candidate :: api",
        "project :: api",
        "triagecompany :: api"
})
package app.lightmove.api.webhook;

import org.springframework.modulith.ApplicationModule;
