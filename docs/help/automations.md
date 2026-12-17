Automation tools such as n8n, Zapier and Make can read and change your positions through Uncava's API, and hear
about changes through webhooks. Until Uncava's own n8n node and Zapier and Make apps arrive, connect them this way.

## Make a key

1. Open **Settings → API keys → Create key**.
2. Name it after the tool, such as "n8n", and tick only what it needs.
3. Copy the key. It is shown once.

Changing data, not only reading it, also needs an admin to allow changes through API keys on the same page.

## n8n

- **Read and change data:** add an **HTTP Request** node. For authentication choose **Header Auth**, with the name
  `Authorization` and the value `Bearer ` followed by your key. Call your Uncava address followed by
  `/api/v1/public/projects`, or any other route of the API.
- **Give an AI Agent your positions:** add an **MCP Client Tool** node. Use your Uncava address followed by
  `/api/v1/mcp`, choose HTTP Streamable, and Bearer authentication with a key that has AI access ticked.
- **Start a workflow when something changes:** add a **Webhook** node that takes `POST`, copy its production URL,
  and ask an admin to add it under **Settings → Webhooks**.

## Zapier

- **Trigger:** choose **Webhooks by Zapier → Catch Hook**, copy its URL, and ask an admin to add it under
  **Settings → Webhooks**.
- **Actions:** choose **Webhooks by Zapier → Custom Request**, with the header `Authorization: Bearer ` followed by
  your key.

## Make

- **Trigger:** choose **Webhooks → Custom webhook**, copy its address, and ask an admin to add it under
  **Settings → Webhooks**.
- **Actions:** choose **HTTP → Make a request**, with the header `Authorization: Bearer ` followed by your key.

## Good to know

- **A webhook message names records by id.** Read what you need with your key.
- **A webhook address is a secret.** Anyone who has it can send to it. Where the tool lets you, check the
  `webhook-signature` header against the signing secret.
- **A tool that sets up its own webhook** needs a key with `webhooks:subscribe` beside what it reads. It hears only
  what that key can read, and stops when the key is revoked or expires.
- **Each key may make 60 requests a minute.** In a loop over many rows, wait between calls.
- **The full reference** is at your Uncava address followed by `/api/v1/public/docs`.
