/** <b>Prompt evals</b>: runs a prompt version over its cases and answers the registry's promotion gate. */
@ApplicationModule(allowedDependencies = {
        "promptregistry :: api"
})
package app.lightmove.api.prompteval;

import org.springframework.modulith.ApplicationModule;
