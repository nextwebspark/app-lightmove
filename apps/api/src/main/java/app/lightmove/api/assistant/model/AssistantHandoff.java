package app.lightmove.api.assistant.model;

/** A link under the answer to the screen where the person does what the assistant may not; its address is ours. */
public record AssistantHandoff(String action, String label, String url) {}
