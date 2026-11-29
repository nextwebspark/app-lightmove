/**
 * <b>Migration from another platform</b> (docs/data-migration.md). Phase 1 holds the foundation every load needs: the
 * source-id map that makes a re-run idempotent, placeholders for authors who never joined, rich-text conversion and
 * the bundle format's validator. It writes through the feature services, never their tables; none depends back.
 */
package app.lightmove.api.migration;
