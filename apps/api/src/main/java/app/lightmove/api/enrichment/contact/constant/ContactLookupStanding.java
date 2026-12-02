package app.lightmove.api.enrichment.contact.constant;

/** Whether a workspace may look contacts up (#1480), and if not, whose decision it was. */
public enum ContactLookupStanding {
    ALLOWED,
    /** The workspace's admin switched it off. */
    TURNED_OFF,
    /** Its jurisdiction is on the deployment's list, whatever the switch says. */
    LOCKED
}
