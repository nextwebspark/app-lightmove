package app.lightmove.api.enrichment.contact.dto;

/**
 * What the drawer offers. {@code offered}: this deployment can look contacts up at all. {@code enabled}: this workspace
 * may, so Find email and Find phone run. {@code locked}: its jurisdiction holds lookup off (#1480), so the admin's
 * switch cannot turn it on.
 */
public record ContactLookupConfigResponse(boolean offered, boolean enabled, boolean locked) {}
