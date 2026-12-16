/**
 * <b>Migration from another platform</b> (docs/data-migration.md). Phase 1 holds the foundation every load needs: the
 * source-id map that makes a re-run idempotent, placeholders for authors who never joined, rich-text conversion and
 * the bundle format's validator. Phase 2 adds the platform console's migrations (docs/migration-console.md): a
 * migration with its own service account and sandbox, its bundle uploaded in parts, checked where it is stored and
 * staged under the firm's workspace. It writes through the feature services, never their tables; none depends back.
 */
@ApplicationModule(allowedDependencies = {
        "workspace :: api"
})
package app.lightmove.api.migration;

import org.springframework.modulith.ApplicationModule;
