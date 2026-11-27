---
title: Caramel AI Platform Documentation
url: https://docs.caramel.example
version: 2026-11
updated: 2026-11-28
---

# Caramel AI Platform Documentation

This is the complete product documentation for the Caramel Inference API: accounts and API keys, regions, models, request and response formats, streaming, SDKs, rate limits, errors, timeouts, latency, reliability, billing, pricing, privacy, support, troubleshooting, a glossary and the 2026 changelog.

> **Synthetic training data.** Caramel AI is a fictional company created by HERE AND NOW AI for teaching retrieval-augmented generation (RAG). Every name, price, limit and policy in this document is invented, and every domain uses the reserved `.example` suffix. Do not use these facts for any real service.

## 1. About Caramel AI and this documentation

This section introduces Caramel AI, its product the Caramel Inference API, and explains how the Caramel AI documentation is organized and where to get help.

### What Caramel AI provides

Caramel AI offers the Caramel Inference API, a service for running large language models (LLMs) over HTTP. You send a request with a model id and your input, and the API returns generated text, tool calls, structured JSON or embedding vectors. You do not manage GPUs, model weights or servers.

The main endpoint is `POST /v1/chat/completions`. Other endpoints, all under `/v1`, are:

- `POST /v1/embeddings` for embedding vectors
- `GET /v1/models` and `GET /v1/models/{id}` for the model catalog
- `POST /v1/batches`, `GET /v1/batches/{id}` and `POST /v1/batches/{id}/cancel` for asynchronous batch jobs
- `POST /v1/files` for uploading batch input files
- `GET /v1/usage` for usage data
- `POST /v1/moderations` for free content classification
- `POST /v1/completions`, the legacy text completions endpoint (deprecated, still supported until 2027-06-30)

### Important web addresses

| What | Address |
|---|---|
| Console (web dashboard) | https://console.caramel.example |
| Documentation | https://docs.caramel.example |
| Pricing page | https://caramel.example/pricing |
| Status page | https://status.caramel.example |
| Community forum | https://community.caramel.example |
| Acceptable Use Policy | https://caramel.example/aup |
| Default API base URL (us-east) | https://api.caramel.example/v1 |

### Contact email addresses

| Topic | Email |
|---|---|
| Technical support | support@caramel.example |
| Invoices, payments, billing disputes and refunds | billing@caramel.example |
| Security issues and vulnerability reports | security@caramel.example |
| Enterprise contracts and sales questions | sales@caramel.example |

### How a Caramel AI account is structured

A Caramel AI account follows the hierarchy Organization → Projects → API keys.

- **Billing is per organization.** One invoice covers all projects in the organization.
- **Rate limits, usage and spend limits are per project.** Each project tracks its own consumption.
- **API keys belong to a project.** A key can only be used with its project's home region.

### Models covered in this documentation

The current Caramel AI model catalog is caramel-swift-8b, caramel-core-70b, caramel-reason-120b, caramel-coder-34b, caramel-vision-34b (preview) and caramel-embed-v2. The older model caramel-core-v1 was deprecated on 2026-07-01 and retires on 2026-12-31.

### Conventions used in this documentation

- Code samples read the API key from the environment variable `CARAMEL_API_KEY` and send it as `Authorization: Bearer <key>`.
- Code samples use the default base URL `https://api.caramel.example/v1` unless a section is about another region.
- Official SDKs are at version 2.3.0: Python (`caramel-ai`), JavaScript and TypeScript (`@caramel-ai/sdk`) and Java (`ai.caramel:caramel-java`).
- Prices are in USD per 1 million tokens. Only caramel-swift-8b, caramel-core-70b and caramel-reason-120b have prices listed in the docs. For every other model, check https://caramel.example/pricing.
- Times such as daily limit resets and monthly spend resets are in UTC.

### Getting help

If you ask "where do I get help with an error?", the answer depends on your usage tier:

| Tier | Support channel | First response target |
|---|---|---|
| Free | Community forum | Best effort |
| Developer | Email support@caramel.example | 2 business days |
| Scale | Email and Console chat | 1 business day |
| Enterprise | 24/7 phone, email and shared Slack channel | P1 1 hour, P2 4 hours, P3 1 business day |

When you contact Caramel AI support, always include the `X-Request-Id` response header value, the timestamp in UTC, the model and your project id. Never send your API key to support. During incidents, check https://status.caramel.example first.

Related sections: 2 Quickstart; 3 Organizations, projects and members; 8 Model catalog overview; 40 Support plans and contacting support.

## 2. Quickstart: your first request in five minutes

This section walks you through sending your first Caramel Inference API request: creating an account, a project and an API key, then calling `POST /v1/chat/completions` with curl, the Python SDK, the JavaScript SDK or Java.

### Step 1: Sign up

Create an account in the Console at https://console.caramel.example. New accounts start on the Free tier with a $5 trial credit that is valid for 30 days. The Free tier allows 20 requests per minute, 40,000 tokens per minute, 2 concurrent streams and 200 requests per day. Adding a payment method moves you to the Developer tier.

### Step 2: Create a project and pick its region

Create a project in the Console. You choose the project's home region at creation:

- us-east (Virginia): `https://api.caramel.example/v1` (default)
- eu-west (Frankfurt): `https://eu-west.api.caramel.example/v1`
- ap-south (Mumbai): `https://ap-south.api.caramel.example/v1`

The home region cannot be changed later. If you need another region, create a new project.

### Step 3: Create an API key

Go to Console → Project → Settings → API keys and create a key. The key is shown only once, so copy it now. New keys get the `inference` scope by default, which covers chat, completions, embeddings and batches. Production keys start with `crml_live_`.

Store the key in an environment variable:

```bash
export CARAMEL_API_KEY="crml_live_your_key_here"
```

### Step 4: Send a request with curl

```bash
curl https://api.caramel.example/v1/chat/completions \
  -H "Authorization: Bearer $CARAMEL_API_KEY" \
  -H "Content-Type: application/json" \
  -d '{
    "model": "caramel-core-70b",
    "messages": [
      {"role": "system", "content": "You are a helpful assistant."},
      {"role": "user", "content": "Explain what an API key is in one sentence."}
    ]
  }'
```

The reply text is in `choices[0].message.content`. The `usage` object reports `prompt_tokens`, `completion_tokens` and `total_tokens`. If you do not set `max_tokens`, the default is 1024. The default `temperature` is 0.7.

### Step 5: Use the Python SDK

```bash
pip install caramel-ai
```

```python
import caramel

client = caramel.Client()  # reads CARAMEL_API_KEY

response = client.chat.completions.create(
    model="caramel-core-70b",
    messages=[{"role": "user", "content": "Say hello in three languages."}],
)
print(response.choices[0].message.content)
```

The Python SDK (version 2.3.0) retries failed requests 2 times by default (configurable with `max_retries`) and uses a default timeout of 120 seconds.

### Or use the JavaScript or TypeScript SDK

The JavaScript SDK requires Node 18 or later.

```bash
npm install @caramel-ai/sdk
```

```javascript
import Caramel from "@caramel-ai/sdk";

const client = new Caramel(); // reads CARAMEL_API_KEY

const response = await client.chat.completions.create({
  model: "caramel-core-70b",
  messages: [{ role: "user", content: "Say hello in three languages." }],
});
console.log(response.choices[0].message.content);
```

### Or use Java

The Java SDK is available from Maven as `ai.caramel:caramel-java:2.3.0` and needs Java 17 or later. Create a client with `CaramelClient client = CaramelClient.fromEnv();`, which reads `CARAMEL_API_KEY`. You can also call the HTTP API directly with the JDK HTTP client:

```java
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

public class Quickstart {
    public static void main(String[] args) throws Exception {
        String body = """
            {"model": "caramel-core-70b",
             "messages": [{"role": "user", "content": "Say hello."}]}
            """;
        HttpRequest request = HttpRequest.newBuilder()
            .uri(URI.create("https://api.caramel.example/v1/chat/completions"))
            .header("Authorization", "Bearer " + System.getenv("CARAMEL_API_KEY"))
            .header("Content-Type", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString(body))
            .build();
        HttpResponse<String> response = HttpClient.newHttpClient()
            .send(request, HttpResponse.BodyHandlers.ofString());
        System.out.println(response.body());
    }
}
```

### Trying it for free with a test key

Test keys start with `crml_test_`. They are free, only work with caramel-swift-8b, are limited to 10 requests per minute, and return real responses marked `"test": true`. If you use a test key, set `"model": "caramel-swift-8b"`.

### Common first-request errors

- 401 `missing_api_key`: the `Authorization` header is missing. Check that `CARAMEL_API_KEY` is set in the shell that runs your code.
- 401 `invalid_api_key`: the key is mistyped, truncated or revoked.
- 403 `region_mismatch`: you called a different region's base URL than your project's home region.
- 404 `model_not_found`: the model id is misspelled.
- 402 `trial_expired`: the 30-day trial has ended. Add a payment method in the Console.

### Next steps

Set `"stream": true` to receive tokens as they are generated over server-sent events, which makes replies appear faster in chat interfaces.

Related sections: 4 API keys; 15 Chat completions request reference; 17 Streaming responses; 25 Python SDK.

## 3. Organizations, projects and members

This section explains how Caramel AI organizes an account into an organization, projects and API keys, which settings live at each level, and how to plan projects for environments, regions and teams.

### The hierarchy: Organization → Projects → API keys

Every Caramel AI account has three levels:

1. **Organization**: the top level. It holds billing, payment methods, prepaid credits and invoices.
2. **Projects**: each organization contains one or more projects. A project holds API keys, a home region, rate limits, usage data and a spend limit.
3. **API keys**: each key belongs to exactly one project. A project can have at most 20 active keys.

### What is set at the organization level

- **Billing.** Billing is per organization. Usage from all projects is billed monthly in arrears, and an invoice is issued on the 1st of each month in USD. The card on file is charged automatically. Enterprise customers can pay by invoice, net 30.
- **Prepaid credits.** You can buy $10 to $10,000 in credits in the Console. Credits are used before the card and expire 12 months after purchase.
- **Usage tier.** Tier upgrades (Free, Developer, Scale) are automatic and are checked hourly. The Scale tier is granted automatically after $500 cumulative paid spend and 14 days since the first payment. If a payment fails, there is a 7-day grace period, after which the organization drops to Free tier limits.
- **Organization owner.** The organization owner receives important security emails. For example, if a key is detected on public GitHub, Caramel AI revokes it automatically and emails the organization owner.
- **Data Processing Agreement.** A GDPR Data Processing Agreement is available in the Console for all paid tiers.

### What is set at the project level

| Setting | Detail |
|---|---|
| Home region | us-east, eu-west or ap-south, chosen at creation; cannot be changed later |
| API keys | Created in Console → Project → Settings → API keys; max 20 active keys per project |
| Rate limits | Requests per minute, tokens per minute and concurrent streams, applied per project and per model |
| Usage | Console → Usage shows usage per project, model, key and day, updated every 5 minutes |
| Spend limit | Monthly limit with an email alert at 80%; at 100% requests return 402 `spend_limit_reached` |
| Project id | Include it in every support request |

### Why use more than one project

Because rate limits, usage and spend limits are tracked per project, projects are the natural way to separate workloads:

- **Environments.** Use one project for production and another for staging or development, so a test script cannot consume production spend or rate limits.
- **Regions.** A project has exactly one home region. If you serve customers in the EU and in India, create one project with home region eu-west and another with home region ap-south.
- **Budgets.** Give each team or product its own project and spend limit. When a project reaches 100% of its monthly limit, only that project returns 402 `spend_limit_reached` until the limit is raised or the month resets at 00:00 UTC on the 1st.
- **Cost reporting.** Usage can be grouped per project in the Console, and exported as CSV.

### "Can I move a project to another region?"

No. The home region is fixed when the project is created. To change regions, create a new project in the target region, create new API keys in it, update your base URL (for example to `https://eu-west.api.caramel.example/v1`), and then revoke the keys in the old project. Calling another region's base URL with a key returns 403 `region_mismatch`.

### Members and access

People in your organization use the Console at https://console.caramel.example to manage projects, keys, usage and billing. Treat Console access as sensitive: anyone who can create keys in a project can spend that project's budget. Good practices:

- Keep the number of people who can create `full` scope keys small. A `full` scope key can manage other keys through the key management API.
- Give dashboards and reporting tools keys with the `read_usage` scope only. These keys can call `GET /v1/usage` but cannot run inference.
- Review active keys regularly and revoke any that are no longer used. Revocation takes effect within 60 seconds globally.

### Finding your project id

Your project id is shown in the Console for each project. Caramel AI support asks for it, together with the `X-Request-Id` header value, the UTC timestamp and the model, to investigate a request. Never send an API key to support.

Related sections: 4 API keys; 6 Base URLs, regions and data residency; 29 Rate limits and usage tiers; 37 Invoices, payment methods, credits and spend limits.

## 4. API keys: create, scope, rotate and revoke

This section explains how Caramel AI API keys work: how to create them, which scopes and prefixes they have, how to set an expiry, and how to rotate and revoke keys without downtime.

### Creating a key

Create keys in the Console at Console → Project → Settings → API keys. Each key belongs to one project and works only with that project's home region. The full key is shown only once, at creation. If you lose it, you cannot view it again: create a new key and revoke the old one.

A project can have at most 20 active keys. If you hit the limit, revoke keys you no longer use before creating new ones.

### Key prefixes: live and test keys

| Prefix | Purpose | Billing | Models | Rate limit |
|---|---|---|---|---|
| `crml_live_` | Production use | Billed per token | All models available to your project | Your tier's limits |
| `crml_test_` | Testing and CI | Free | caramel-swift-8b only | 10 requests per minute |

Test key responses are real model output, marked with `"test": true`. If you get an error when calling caramel-core-70b with a `crml_test_` key, that is expected: test keys only work with caramel-swift-8b.

### Scopes

Every key has one scope. The default scope is `inference`.

| Scope | Allows |
|---|---|
| `inference` | Chat completions, completions, embeddings and batches |
| `read_usage` | `GET /v1/usage` only |
| `full` | Everything, including the key management API |

Use the smallest scope that does the job. A cost dashboard only needs `read_usage`. An application backend needs `inference`. Reserve `full` for automation that creates or revokes keys. Calling an endpoint that your key's scope does not cover returns 403 `insufficient_scope`.

### Key expiry

You can set an optional expiry when you create a key: 30, 90, 180 or 365 days. After expiry, requests return 401 `api_key_expired`. Expiry is optional, so a key without one stays active until you revoke it. Short-lived keys limit the damage if a key leaks, but you must rotate them before they expire.

### Using a key

Send the key in the `Authorization` header as a bearer token:

```bash
curl https://api.caramel.example/v1/models \
  -H "Authorization: Bearer $CARAMEL_API_KEY"
```

The official SDKs read the `CARAMEL_API_KEY` environment variable automatically:

```python
import caramel
client = caramel.Client()  # uses CARAMEL_API_KEY
```

```javascript
import Caramel from "@caramel-ai/sdk";
const client = new Caramel(); // uses CARAMEL_API_KEY
```

```java
CaramelClient client = CaramelClient.fromEnv(); // uses CARAMEL_API_KEY
```

### Rotating a key without downtime

Rotate keys on a schedule, when a team member with access leaves, or before an expiry date. Because a project allows up to 20 active keys, old and new keys can be active at the same time during the switch:

1. Create a new key in Console → Project → Settings → API keys with the same scope as the old key.
2. Store the new key in your secret manager or environment configuration as `CARAMEL_API_KEY`.
3. Deploy or restart your services so they pick up the new key.
4. Confirm in Console → Usage (per key, updated every 5 minutes) that traffic has moved to the new key.
5. Revoke the old key.

### Revoking a key

Revoke a key in the Console on the same API keys page. Revocation takes effect within 60 seconds globally. After that, requests with the revoked key return 401 `invalid_api_key`. Revocation cannot be undone; create a new key if you need access again.

Caramel AI also revokes keys for you: if a key is detected on public GitHub, it is revoked automatically and the organization owner is emailed. If your application suddenly gets 401 `invalid_api_key` and nobody revoked the key, check your email for a leak notice.

### Quick answers

- "How many API keys can I have?" At most 20 active keys per project.
- "Can I see my key again?" No. It is shown only once.
- "How fast does revocation work?" Within 60 seconds globally.
- "What expiry options are there?" 30, 90, 180 or 365 days, or no expiry.

Related sections: 3 Organizations, projects and members; 5 Authentication errors and API key security; 38 Usage monitoring; 39 Data privacy, retention, security and compliance.

## 5. Authentication errors and API key security

This section explains the Caramel Inference API authentication and permission errors (HTTP 401 and 403), how to fix each one, and how to keep Caramel AI API keys secure.

### How authentication works

Every request must include the header `Authorization: Bearer <key>`, where the key starts with `crml_live_` or `crml_test_`. The SDKs read the key from the `CARAMEL_API_KEY` environment variable. Errors use this body format:

```json
{
  "error": {
    "type": "authentication_error",
    "code": "invalid_api_key",
    "message": "...",
    "param": null,
    "request_id": "..."
  }
}
```

### 401 authentication_error codes

| Code | Meaning | How to fix |
|---|---|---|
| `missing_api_key` | No `Authorization` header was sent | Set the header as `Authorization: Bearer <key>`. Check that `CARAMEL_API_KEY` is set in the process that runs your code. |
| `invalid_api_key` | The key is unknown, mistyped, truncated or revoked | Copy the key again, check for extra spaces or quotes, or create a new key. Revocation takes effect within 60 seconds, and leaked keys found on public GitHub are revoked automatically. |
| `api_key_expired` | The key passed its expiry date (30, 90, 180 or 365 days) | Create a new key and update your configuration. |

### 403 permission_error codes

| Code | Meaning | How to fix |
|---|---|---|
| `insufficient_scope` | The key's scope does not cover this endpoint | `inference` covers chat, completions, embeddings and batches. `read_usage` covers only `GET /v1/usage`. `full` covers everything, including key management. Use a key with the right scope. |
| `region_mismatch` | The key was used on another region's base URL | Use your project's home region URL: `https://api.caramel.example/v1` (us-east), `https://eu-west.api.caramel.example/v1` or `https://ap-south.api.caramel.example/v1`. |
| `model_not_enabled` | The requested model is not enabled for your project | Check the model id, try a model that is enabled, or contact support with your project id. |

### "I see 401 invalid_api_key but the key looks right"

Work through this checklist:

1. Confirm the header format is exactly `Authorization: Bearer crml_live_...`, with one space after `Bearer`.
2. Print the length of the key your code actually loads (not the key itself) to catch truncation or a trailing newline.
3. Make sure the key was not revoked in the Console, and check the organization owner's email for an automatic leak revocation notice.
4. If you use a test key (`crml_test_`), remember it only works with caramel-swift-8b and is limited to 10 requests per minute.

### Do not retry 401 and 403

Authentication and permission errors are not temporary. The recommended retry policy says never retry 400, 401, 403, 404 or 422 errors. Retrying a 401 only adds load and log noise; fix the key or the scope instead. Requests that fail with 4xx or 5xx errors are not billed.

### Keeping your API keys secure

- **Keep keys on the server.** Never put a Caramel AI key in browser JavaScript, mobile apps or any code shipped to end users. Call the Caramel Inference API from your backend and let your frontend talk to your backend.
- **Use environment variables or a secret manager.** Load the key from `CARAMEL_API_KEY`. Do not hardcode it in source files or commit it to git.
- **Never log keys.** Redact the `Authorization` header in request logs, error reports and traces.
- **Use least privilege.** Give each service the narrowest scope it needs: `read_usage` for dashboards, `inference` for applications, and `full` only for key automation.
- **Use separate keys per service and environment.** With up to 20 active keys per project, you can revoke one compromised key without affecting other services. Per-key usage in the Console helps you spot unexpected traffic.
- **Set an expiry.** Keys can expire after 30, 90, 180 or 365 days.
- **Use test keys in CI.** `crml_test_` keys are free and limited to caramel-swift-8b at 10 requests per minute, so a leaked CI key has limited impact.
- **Pass the `user` field.** The optional `user` request field carries an end-user id for abuse monitoring.

### If a key leaks

1. Revoke the key immediately in Console → Project → Settings → API keys. Revocation takes effect within 60 seconds globally.
2. Create a replacement key and deploy it.
3. Review Console → Usage per key for unexpected traffic.
4. Remove the key from any repository history or files where it appeared.
5. Report security concerns to security@caramel.example.

Caramel AI automatically revokes keys detected on public GitHub and emails the organization owner. Never send your API key to Caramel AI support; send the `X-Request-Id`, UTC timestamp, model and project id instead.

Related sections: 4 API keys; 31 Error codes reference; 39 Data privacy, retention, security and compliance; 41 Troubleshooting FAQ.

## 6. Base URLs, regions and data residency

This section explains the Caramel Inference API base URLs for each region, how a project's home region works, the 403 `region_mismatch` error, and the EU data residency option.

### Regions and base URLs

| Region | Location | Base URL |
|---|---|---|
| us-east (default) | Virginia | `https://api.caramel.example/v1` |
| eu-west | Frankfurt | `https://eu-west.api.caramel.example/v1` |
| ap-south | Mumbai | `https://ap-south.api.caramel.example/v1` |

The ap-south (Mumbai) region launched on 2026-05-20. Each base URL uses the same `/v1` endpoint paths, such as `/chat/completions`, `/embeddings` and `/batches`.

### The project home region

Each Caramel AI project has one home region, chosen when the project is created. The home region cannot be changed later. A key from that project only works with its home region's base URL.

If you call another region's URL with the key, the API returns HTTP 403 with error type `permission_error` and code `region_mismatch`. This is not a temporary error, so do not retry it.

"Why do I get 403 region_mismatch?" Usually because:

- Your project's home region is eu-west or ap-south, but your code or SDK still uses the default `https://api.caramel.example/v1`.
- You copied a key from a different project than the one your base URL was configured for.
- An environment variable for the base URL differs between staging and production.

To fix it, use the base URL that matches the project's home region, shown in the Console for each project.

### Calling a specific region

Example for a project whose home region is eu-west:

```bash
curl https://eu-west.api.caramel.example/v1/chat/completions \
  -H "Authorization: Bearer $CARAMEL_API_KEY" \
  -H "Content-Type: application/json" \
  -d '{
    "model": "caramel-core-70b",
    "messages": [{"role": "user", "content": "Hello from Frankfurt"}]
  }'
```

Example for a project whose home region is ap-south:

```bash
curl https://ap-south.api.caramel.example/v1/chat/completions \
  -H "Authorization: Bearer $CARAMEL_API_KEY" \
  -H "Content-Type: application/json" \
  -d '{"model": "caramel-swift-8b", "messages": [{"role": "user", "content": "Hello from Mumbai"}]}'
```

When you configure an SDK or an OpenAI-compatible client, set its base URL to the home region's URL. Keep the base URL in configuration next to `CARAMEL_API_KEY`, so the key and the region always change together.

### Moving to another region

Because a home region cannot be changed, moving to another region means:

1. Create a new project and choose the target region as its home region.
2. Create API keys in the new project.
3. Update your application's base URL and `CARAMEL_API_KEY` together.
4. Set a spend limit on the new project, because spend limits are per project.
5. Revoke the keys in the old project once traffic has moved.

### Choosing a region for latency

Calling the region closest to your servers reduces network round-trip time. Typical time-to-first-token figures published for Caramel AI models (caramel-swift-8b about 150 ms, caramel-core-70b about 350 ms, caramel-reason-120b about 1.2 s at low reasoning effort) are p50 values measured in us-east with prompts under 2,000 tokens. Choose the region near where your application runs, not necessarily near your end users, since your backend makes the API calls.

### EU data residency

EU data residency means data is processed and stored only in eu-west (Frankfurt). It is available on the Scale and Enterprise tiers. The Scale tier is granted automatically after $500 cumulative paid spend and 14 days since your first payment; Enterprise requires a contract with sales (sales@caramel.example).

If you ask "does using the eu-west URL give me EU data residency?", the answer is that EU data residency, with data processed and stored only in eu-west, is a feature of the Scale and Enterprise tiers. Check your tier in the Console.

### Data handling in every region

The same data rules apply in all regions:

- API inputs and outputs are not used to train models.
- Default retention is 30 days for abuse monitoring, then data is deleted.
- Zero Data Retention (ZDR), where nothing is stored after the response, is available on Enterprise.
- Traffic is encrypted with TLS 1.2 or later in transit and AES-256 at rest.

Related sections: 3 Organizations, projects and members; 5 Authentication errors and API key security; 33 Latency optimization; 39 Data privacy, retention, security and compliance.

## 7. API conventions: versioning, request IDs, idempotency and pagination

This section explains the general conventions of the Caramel Inference API: path and dated versioning with `Caramel-Version`, the `X-Request-Id` header, `Idempotency-Key` for safe retries, request size limits, the error format and list pagination.

### Versioning

The Caramel Inference API uses a path version, `v1`, in every URL, for example `https://api.caramel.example/v1/chat/completions`.

You can also pin behavior to a dated API version with the optional `Caramel-Version` header. The latest dated version is `2026-09-01`. It adds `reasoning_tokens` to the `usage` object and makes the `json_schema` response format generally available.

```bash
curl https://api.caramel.example/v1/chat/completions \
  -H "Authorization: Bearer $CARAMEL_API_KEY" \
  -H "Content-Type: application/json" \
  -H "Caramel-Version: 2026-09-01" \
  -d '{"model": "caramel-core-70b", "messages": [{"role": "user", "content": "Hi"}]}'
```

Pinning a dated version is useful when you want response shapes to stay stable across your deployments.

### Request IDs

Every response includes an `X-Request-Id` header, including error responses. Error bodies also contain the same value as `error.request_id`. Log it for every request. When you contact Caramel AI support, include the `X-Request-Id`, the UTC timestamp, the model and your project id. Never include your API key.

```python
import requests, os
r = requests.post(
    "https://api.caramel.example/v1/chat/completions",
    headers={"Authorization": f"Bearer {os.environ['CARAMEL_API_KEY']}"},
    json={"model": "caramel-swift-8b", "messages": [{"role": "user", "content": "Hi"}]},
)
print(r.status_code, r.headers.get("X-Request-Id"))
```

### Idempotency keys

POST requests accept an `Idempotency-Key` header. If a network error leaves you unsure whether a request succeeded, retry it with the same key and the API will not process it twice.

- Idempotency keys are stored for 24 hours.
- Reusing the same key with a different request body returns HTTP 409, type `conflict_error`, code `idempotency_conflict`. Do not retry a 409; use a new key for a new request.
- Generate a fresh unique value, such as a UUID, for each logical operation.

```bash
curl https://api.caramel.example/v1/chat/completions \
  -H "Authorization: Bearer $CARAMEL_API_KEY" \
  -H "Content-Type: application/json" \
  -H "Idempotency-Key: 7f3c2a9e-order-summary-request" \
  -d '{"model": "caramel-core-70b", "messages": [{"role": "user", "content": "Summarize order history"}]}'
```

Idempotency keys matter most for operations with side effects, such as creating a batch with `POST /v1/batches`, and for any client with automatic retries. The official SDKs retry failed requests (the Python SDK retries 2 times by default).

### Request size limit

The maximum request body is 10 MB. Larger bodies return HTTP 413, type `invalid_request_error`, code `payload_too_large`. For large offline workloads, use the Batch API, which accepts JSONL files of up to 50,000 requests or 200 MB through `POST /v1/files`.

### Error format

All errors use the same JSON body:

```json
{"error": {"type": "...", "code": "...", "message": "...", "param": "...", "request_id": "..."}}
```

- `type` is the error category, such as `invalid_request_error` or `rate_limit_error`.
- `code` is the specific reason, such as `invalid_parameter` or `rate_limit_exceeded`.
- `param` names the request field that caused the error, when there is one.
- `request_id` matches the `X-Request-Id` header.

Requests that fail with a 4xx or 5xx status are not billed.

### Pagination

List endpoints, such as `GET /v1/models`, use cursor pagination:

- `limit`: number of items to return. Default 20, maximum 100.
- `after`: a cursor that tells the API to return the items that come after it.

```bash
curl "https://api.caramel.example/v1/models?limit=100" \
  -H "Authorization: Bearer $CARAMEL_API_KEY"
```

To read the next page, send the same request with the `after` cursor set. Keep requesting pages until no more items are returned.

### Other conventions

- Request and response bodies are JSON, except streaming responses, which use server-sent events (`Content-Type: text/event-stream`).
- Usage queries use dates in `YYYY-MM-DD` format, for example `GET /v1/usage?start=YYYY-MM-DD&end=YYYY-MM-DD&group_by=model`. `group_by` accepts `model`, `key` or `day`.
- Rate-limit headers such as `X-RateLimit-Remaining-Requests` and `X-RateLimit-Remaining-Tokens` are returned on responses, and `Retry-After` (in seconds) is returned on 429 responses.

Related sections: 15 Chat completions request reference; 30 Handling 429 errors and retries; 31 Error codes reference; 40 Support plans and contacting support.

## 8. Model catalog overview

This section lists every model in the Caramel AI model catalog, with each model's type, context window, maximum output and status, and shows how to list models with the Caramel Inference API.

### Current models

| Model | Type | Context window | Max output | Notes |
|---|---|---|---|---|
| caramel-swift-8b | Chat | 32,768 tokens | 4,096 tokens | Fastest; typical time to first token about 150 ms |
| caramel-core-70b | Chat | 131,072 tokens | 8,192 tokens | General purpose, best default; time to first token about 350 ms |
| caramel-reason-120b | Chat, reasoning | 200,000 tokens | 16,384 tokens (including reasoning tokens) | Step-by-step reasoning; time to first token about 1.2 s at low effort, several seconds at high effort |
| caramel-coder-34b | Chat, code | 65,536 tokens | 8,192 tokens | Code generation and review |
| caramel-vision-34b | Chat, image input | 65,536 tokens | 4,096 tokens | Preview; PNG, JPEG and WebP images; not covered by the SLA |
| caramel-embed-v2 | Embeddings | 8,192 tokens input | Not applicable | 1,024 dimensions by default; vectors are L2-normalized |

The context window is the total number of tokens the model can consider, including your prompt. Max output is the largest value you can set for `max_tokens`. The default `max_tokens` is 1024, and it cannot exceed the model's max output. If you ask for more, the API returns 422 `max_tokens_too_large`. If the prompt is too long for the context window, the API returns 422 `context_length_exceeded`.

### Aliases

The alias `caramel-core-latest` points to caramel-core-70b. You can send either name in the `model` field. The response's `model` field tells you which model served the request.

### Deprecated models

caramel-core-v1 was deprecated on 2026-07-01 and is retired on 2026-12-31. After retirement, requests to it return 404 `model_retired`. Migrate to caramel-core-70b. Caramel AI gives at least 90 days notice by email and in the changelog before a model is retired, and deprecated models keep working until their retirement date.

### Prices

The documentation lists prices (USD per 1 million tokens) for three models only:

| Model | Input | Output | Cached input |
|---|---|---|---|
| caramel-swift-8b | $0.10 | $0.30 | $0.025 |
| caramel-core-70b | $0.60 | $1.80 | $0.15 |
| caramel-reason-120b | $2.50 | $10.00 | $0.625 |

For caramel-coder-34b, caramel-vision-34b and caramel-embed-v2, see https://caramel.example/pricing. Batch API requests get a 50% discount on input and output.

### Listing models with the API

`GET /v1/models` returns the catalog and `GET /v1/models/{id}` returns one model.

```bash
curl https://api.caramel.example/v1/models \
  -H "Authorization: Bearer $CARAMEL_API_KEY"

curl https://api.caramel.example/v1/models/caramel-core-70b \
  -H "Authorization: Bearer $CARAMEL_API_KEY"
```

The list endpoint paginates with `limit` (default 20, maximum 100) and an `after` cursor. A request for an unknown model id returns 404 `model_not_found`. Check the spelling: model ids are lowercase with hyphens, such as `caramel-swift-8b`.

### Feature support by model

- **Streaming** (`stream: true`): all chat models.
- **Reasoning output** (`reasoning_effort`, `reasoning_content`): caramel-reason-120b only.
- **Image input**: caramel-vision-34b only (preview), up to 5 images per request, each up to 2 MB, so a full request stays under the 10 MB body limit.
- **Prompt caching**: automatic on caramel-swift-8b, caramel-core-70b and caramel-reason-120b for identical prompt prefixes of at least 1,024 tokens.
- **Test keys** (`crml_test_`): caramel-swift-8b only.
- **Embeddings**: caramel-embed-v2 through `POST /v1/embeddings`.

### Rate limits by model

Rate limits are per project and per model, so traffic to caramel-swift-8b does not use up your caramel-core-70b limits. caramel-reason-120b has limits of one fifth of the tier table values. For example, on the Developer tier it allows 100 requests per minute and 100,000 tokens per minute, compared with 500 requests per minute and 500,000 tokens per minute for other models.

Related sections: 9 caramel-swift-8b; 10 caramel-core-70b; 13 Choosing the right model; 14 Model lifecycle.

## 9. Model guide: caramel-swift-8b

This section describes caramel-swift-8b, the fastest and lowest-cost chat model in the Caramel AI catalog, including its limits, latency, pricing, best uses and example requests.

### Specifications

| Property | Value |
|---|---|
| Model id | `caramel-swift-8b` |
| Type | Chat |
| Context window | 32,768 tokens |
| Max output | 4,096 tokens |
| Typical time to first token | About 150 ms (p50, us-east, prompt under 2,000 tokens) |
| Typical output speed | About 180 tokens per second |
| Input price | $0.10 per 1 million tokens |
| Output price | $0.30 per 1 million tokens |
| Cached input price | $0.025 per 1 million tokens |
| Works with test keys | Yes (the only model that does) |

### When to use caramel-swift-8b

caramel-swift-8b is the right choice when speed and cost matter more than deep reasoning:

- Classification, routing and intent detection, for example "is this message about billing or a technical problem?"
- Short extraction tasks, such as pulling an order number or email address out of text
- Autocomplete, suggestions and short rewrites where users expect an instant response
- Summaries of short documents that fit within 32,768 tokens
- High-volume pipelines where the per-token price dominates cost
- Development and CI, because `crml_test_` keys are free and only work with caramel-swift-8b

### When to choose a different model

- If answers need multi-step reasoning, careful math or planning, use caramel-reason-120b.
- If prompts exceed 32,768 tokens or answers need more than 4,096 output tokens, use caramel-core-70b (131,072-token context, 8,192 max output).
- If quality on open-ended questions is not good enough, caramel-core-70b is the general-purpose default.
- For code generation and review, consider caramel-coder-34b.

### Example: classification with curl

```bash
curl https://api.caramel.example/v1/chat/completions \
  -H "Authorization: Bearer $CARAMEL_API_KEY" \
  -H "Content-Type: application/json" \
  -d '{
    "model": "caramel-swift-8b",
    "temperature": 0,
    "max_tokens": 5,
    "messages": [
      {"role": "system", "content": "Classify the message as billing, technical or other. Reply with one word."},
      {"role": "user", "content": "My invoice shows the wrong company name."}
    ]
  }'
```

Setting a low `max_tokens` keeps responses short and also helps with rate limits: tokens-per-minute admission counts prompt tokens plus `max_tokens`, and is corrected after completion.

### Example: streaming with the Python SDK

```python
import caramel

client = caramel.Client()  # reads CARAMEL_API_KEY

stream = client.chat.completions.create(
    model="caramel-swift-8b",
    messages=[{"role": "user", "content": "Suggest three names for a coffee shop."}],
    stream=True,
)
for chunk in stream:
    delta = chunk.choices[0].delta.content
    if delta:
        print(delta, end="", flush=True)
```

### Example: JavaScript SDK

```javascript
import Caramel from "@caramel-ai/sdk";

const client = new Caramel();
const res = await client.chat.completions.create({
  model: "caramel-swift-8b",
  messages: [{ role: "user", content: "Rewrite this politely: send me the file now" }],
  max_tokens: 100,
});
console.log(res.choices[0].message.content);
```

### Limits and errors to expect

- Rate limits are per project and per model. On the Free tier caramel-swift-8b allows 20 requests per minute, 40,000 tokens per minute and 200 requests per day; on Developer 500 requests per minute and 500,000 tokens per minute; on Scale 3,000 requests per minute and 4,000,000 tokens per minute.
- Test keys are limited to 10 requests per minute.
- A prompt longer than the 32,768-token context window returns 422 `context_length_exceeded`.
- A `max_tokens` above 4,096 returns 422 `max_tokens_too_large`.

### Cost tips

caramel-swift-8b supports automatic prompt caching for identical prompt prefixes of at least 1,024 tokens. Cached input is billed at $0.025 per 1 million tokens, 25% of the input price. The cache lasts 5 minutes and is refreshed on each hit. For offline jobs, the Batch API gives a 50% discount on input and output.

Related sections: 8 Model catalog overview; 10 caramel-core-70b; 13 Choosing the right model; 33 Latency optimization.

## 10. Model guide: caramel-core-70b

This section describes caramel-core-70b, the general-purpose chat model and recommended default in the Caramel AI catalog, including its limits, latency, pricing, best uses and example requests.

### Specifications

| Property | Value |
|---|---|
| Model id | `caramel-core-70b` |
| Alias | `caramel-core-latest` points to caramel-core-70b |
| Type | Chat |
| Context window | 131,072 tokens |
| Max output | 8,192 tokens |
| Typical time to first token | About 350 ms (p50, us-east, prompt under 2,000 tokens) |
| Typical output speed | About 90 tokens per second |
| Input price | $0.60 per 1 million tokens |
| Output price | $1.80 per 1 million tokens |
| Cached input price | $0.15 per 1 million tokens |

### When to use caramel-core-70b

caramel-core-70b is the best default for most applications. Start with it unless you have a clear reason to choose another model:

- Customer support assistants and chatbots that need multi-turn conversations
- Question answering over long documents, using the 131,072-token context window
- Drafting and editing emails, reports and product descriptions
- Tool calling (up to 128 tools per request) and structured outputs with `response_format`
- Summaries and analysis that need more nuance than caramel-swift-8b provides

caramel-core-70b is also the migration target for the deprecated caramel-core-v1. caramel-core-v1 was deprecated on 2026-07-01 and retires on 2026-12-31; after that, requests to it return 404 `model_retired`.

### When to choose a different model

- For the lowest latency and cost on simple tasks, use caramel-swift-8b (about 150 ms time to first token, $0.10 input and $0.30 output per 1 million tokens).
- For hard multi-step problems, math and planning, use caramel-reason-120b.
- For a context window above 131,072 tokens, use caramel-reason-120b (200,000 tokens).
- For image input, use caramel-vision-34b (preview).

### Example: support assistant with curl

```bash
curl https://api.caramel.example/v1/chat/completions \
  -H "Authorization: Bearer $CARAMEL_API_KEY" \
  -H "Content-Type: application/json" \
  -d '{
    "model": "caramel-core-70b",
    "max_tokens": 800,
    "temperature": 0.3,
    "messages": [
      {"role": "system", "content": "You are a support assistant for an online store. Be concise."},
      {"role": "user", "content": "How do I change the shipping address on my order?"}
    ]
  }'
```

### Example: Python SDK with JSON output

```python
import caramel

client = caramel.Client()

response = client.chat.completions.create(
    model="caramel-core-70b",
    response_format={"type": "json_object"},
    messages=[
        {"role": "system", "content": "Extract name and city as JSON."},
        {"role": "user", "content": "Hi, I am Dana and I live in Lisbon."},
    ],
)
print(response.choices[0].message.content)
print(response.usage.total_tokens)
```

### Example: Spring AI configuration

caramel-core-70b works with Spring AI through the OpenAI-compatible endpoint, using the `spring-ai-starter-model-openai` starter:

```properties
spring.ai.openai.base-url=https://api.caramel.example
spring.ai.openai.api-key=${CARAMEL_API_KEY}
spring.ai.openai.chat.options.model=caramel-core-70b
```

### Limits and errors to expect

- Rate limits are per project and per model: Free 20 requests per minute and 40,000 tokens per minute; Developer 500 requests per minute and 500,000 tokens per minute; Scale 3,000 requests per minute and 4,000,000 tokens per minute.
- A `max_tokens` above 8,192 returns 422 `max_tokens_too_large`.
- A prompt above the 131,072-token context window returns 422 `context_length_exceeded`.
- If you see 503 `model_overloaded`, retry with exponential backoff (base 1 s, factor 2, cap 32 s, max 6 retries, full jitter).

### Cost and latency tips

- Long system prompts benefit from automatic prompt caching. Identical prefixes of at least 1,024 tokens are cached for 5 minutes, refreshed on each hit, and cached input costs $0.15 per 1 million tokens. Check `usage.cached_tokens` to confirm hits.
- At about 90 tokens per second, a long answer takes noticeable time. Use `stream: true` in chat interfaces so users see the first tokens quickly.
- Use the Batch API for offline work to get 50% off input and output.

Related sections: 8 Model catalog overview; 13 Choosing the right model; 14 Model lifecycle; 27 Java SDK and Spring AI integration.

## 11. Model guide: caramel-reason-120b

This section describes caramel-reason-120b, the Caramel AI reasoning model that works through problems step by step, including the `reasoning_effort` parameter, reasoning tokens, limits, latency, pricing and example requests.

### Specifications

| Property | Value |
|---|---|
| Model id | `caramel-reason-120b` |
| Type | Chat, reasoning |
| Context window | 200,000 tokens |
| Max output | 16,384 tokens, including reasoning tokens |
| Typical time to first token | About 1.2 s at low effort, several seconds at high effort |
| Typical output speed | About 60 tokens per second |
| Input price | $2.50 per 1 million tokens |
| Output price | $10.00 per 1 million tokens |
| Cached input price | $0.625 per 1 million tokens |
| General availability | 2026-02-10 |

### When to use caramel-reason-120b

- Multi-step math, logic and quantitative analysis
- Planning tasks, such as breaking a project into ordered steps
- Debugging that needs careful reasoning over long logs or code
- Questions over very long inputs, using the 200,000-token context window
- Cases where caramel-core-70b gives plausible but wrong answers

For simple chat, classification or extraction, caramel-reason-120b is slower and more expensive than needed. Use caramel-core-70b or caramel-swift-8b instead.

### The reasoning_effort parameter

`reasoning_effort` controls how much the model reasons before answering. It accepts `low`, `medium` or `high`, and the default is `medium`. It is supported only on caramel-reason-120b.

| Effort | Effect |
|---|---|
| `low` | Fastest; time to first token about 1.2 s; fewest reasoning tokens |
| `medium` | Default balance of speed and depth |
| `high` | Deepest reasoning; time to first token can be several seconds; most reasoning tokens |

If responses are too slow, lowering `reasoning_effort` is one of the most effective changes.

### Reasoning tokens and billing

The model produces reasoning tokens before the final answer. Reasoning tokens:

- Count toward the 16,384-token max output, so a high effort setting leaves less room for the visible answer. If `finish_reason` is `length`, raise `max_tokens` or lower `reasoning_effort`.
- Are billed as output tokens, at $10.00 per 1 million tokens.
- Are reported in `usage.reasoning_tokens`, which was added in API dated version 2026-09-01.

### Example: curl with high effort

```bash
curl https://api.caramel.example/v1/chat/completions \
  -H "Authorization: Bearer $CARAMEL_API_KEY" \
  -H "Content-Type: application/json" \
  -H "Caramel-Version: 2026-09-01" \
  -d '{
    "model": "caramel-reason-120b",
    "reasoning_effort": "high",
    "max_tokens": 8000,
    "messages": [
      {"role": "user", "content": "A train leaves at 09:40 and arrives at 13:15. A second train is 25 minutes faster. When does it arrive if it leaves at 10:05?"}
    ]
  }'
```

### Example: streaming reasoning with the Python SDK

When streaming, caramel-reason-120b sends `choices[0].delta.reasoning_content` chunks before the `choices[0].delta.content` chunks of the answer.

```python
import caramel

client = caramel.Client()

stream = client.chat.completions.create(
    model="caramel-reason-120b",
    reasoning_effort="low",
    messages=[{"role": "user", "content": "Plan a three-step database migration."}],
    stream=True,
    stream_options={"include_usage": True},
)
for chunk in stream:
    if not chunk.choices:
        continue
    delta = chunk.choices[0].delta
    if getattr(delta, "reasoning_content", None):
        print("[reasoning]", delta.reasoning_content, end="")
    if delta.content:
        print(delta.content, end="")
```

### Timeouts

Because caramel-reason-120b can think for a long time, set longer client timeouts:

- Connect timeout: 10 s.
- Read timeout for non-streaming requests: 300 s when `reasoning_effort` is `high` (120 s is the general recommendation for other non-streaming requests).
- Streaming: a first-token timeout of 30 s and an idle timeout of 60 s.

The server stops a non-streaming request after 600 seconds with 504 `gateway_timeout`, and closes a stream after 60 seconds without a token. Streaming is the safest choice for high effort requests.

### Rate limits

caramel-reason-120b limits are one fifth of the usage tier table values. For example, on the Developer tier it allows 100 requests per minute and 100,000 tokens per minute (other models allow 500 and 500,000). Rate limits are per project and per model.

### Caching

Automatic prompt caching works on caramel-reason-120b. Identical prompt prefixes of at least 1,024 tokens are billed at the cached input price of $0.625 per 1 million tokens.

Related sections: 8 Model catalog overview; 13 Choosing the right model; 18 Reasoning output; 32 Timeouts.

## 12. Model guide: caramel-coder-34b, caramel-vision-34b and caramel-embed-v2

This section describes three specialized Caramel AI models: caramel-coder-34b for code, caramel-vision-34b for image input (preview), and caramel-embed-v2 for embeddings, including their limits and example usage. Prices for these three models are not listed in the docs; see https://caramel.example/pricing.

### caramel-coder-34b

| Property | Value |
|---|---|
| Model id | `caramel-coder-34b` |
| Type | Chat, code |
| Context window | 65,536 tokens |
| Max output | 8,192 tokens |
| Pricing | See https://caramel.example/pricing |

caramel-coder-34b is tuned for code generation and code review. Use it to write functions from a description, explain unfamiliar code, review a diff for bugs, or convert code between languages. It uses the same `POST /v1/chat/completions` endpoint as the other chat models.

```bash
curl https://api.caramel.example/v1/chat/completions \
  -H "Authorization: Bearer $CARAMEL_API_KEY" \
  -H "Content-Type: application/json" \
  -d '{
    "model": "caramel-coder-34b",
    "temperature": 0.2,
    "messages": [
      {"role": "system", "content": "You are a senior code reviewer. List bugs first."},
      {"role": "user", "content": "Review: def avg(xs): return sum(xs) / len(xs)"}
    ]
  }'
```

Tips: a low `temperature` gives more consistent code. A `max_tokens` above 8,192 returns 422 `max_tokens_too_large`. For reasoning-heavy debugging, caramel-reason-120b may do better.

### caramel-vision-34b (preview)

| Property | Value |
|---|---|
| Model id | `caramel-vision-34b` |
| Type | Chat with image input |
| Status | Preview, released 2026-08-15 |
| Context window | 65,536 tokens |
| Max output | 4,096 tokens |
| Image formats | PNG, JPEG, WebP |
| Images per request | Up to 5 |
| Image size | Up to 2 MB each (5 images fit under the 10 MB request limit) |
| SLA | Not covered |
| Pricing | See https://caramel.example/pricing |

caramel-vision-34b accepts images together with text in chat messages. Typical uses are describing screenshots, reading charts, extracting text from photos of documents, and answering questions about product images.

Because caramel-vision-34b is a preview model, it is excluded from the SLA on every tier, including Scale (99.5%) and Enterprise (99.9%). Avoid making it the only path for a critical production workflow. If you ask "why was my image rejected?", check that it is PNG, JPEG or WebP, that it is no larger than 2 MB, and that the request contains no more than 5 images.

### caramel-embed-v2

| Property | Value |
|---|---|
| Model id | `caramel-embed-v2` |
| Endpoint | `POST /v1/embeddings` |
| Max input | 8,192 tokens per input string |
| Inputs per request | A string, or an array of up to 256 strings |
| Default dimensions | 1,024 |
| `dimensions` options | 256, 512 or 1024 |
| `encoding_format` | `float` (default) or `base64` |
| Normalization | Vectors are L2-normalized |
| Pricing | See https://caramel.example/pricing |

caramel-embed-v2 turns text into vectors for semantic search, clustering, deduplication and recommendations.

```bash
curl https://api.caramel.example/v1/embeddings \
  -H "Authorization: Bearer $CARAMEL_API_KEY" \
  -H "Content-Type: application/json" \
  -d '{
    "model": "caramel-embed-v2",
    "input": ["How do I reset my password?", "Password reset steps"],
    "dimensions": 512
  }'
```

Notes for caramel-embed-v2:

- Because vectors are L2-normalized, the dot product of two vectors equals their cosine similarity.
- Smaller `dimensions` values (256 or 512) reduce storage and speed up search. Use the same `dimensions` value for documents and queries, because vectors of different sizes cannot be compared.
- An input longer than 8,192 tokens returns an error; split long documents into smaller pieces first.
- Embeddings requests use an `inference` scope key, the same as chat.

Related sections: 8 Model catalog overview; 13 Choosing the right model; 21 Embeddings API; 34 Reliability, SLA and status page.

## 13. Choosing the right model

This section helps you choose a Caramel AI model by comparing speed, quality, context window, output length and price across caramel-swift-8b, caramel-core-70b, caramel-reason-120b, caramel-coder-34b, caramel-vision-34b and caramel-embed-v2.

### Quick recommendation

If you are not sure, start with caramel-core-70b. It is the general-purpose model and the best default. Then move to a smaller or larger model based on test results.

### Comparison table

| Model | Best for | Context window | Max output | Time to first token (p50) | Output speed | Price per 1M tokens (input / output) |
|---|---|---|---|---|---|---|
| caramel-swift-8b | Fast, simple, high-volume tasks | 32,768 | 4,096 | About 150 ms | About 180 tokens/s | $0.10 / $0.30 |
| caramel-core-70b | General purpose, best default | 131,072 | 8,192 | About 350 ms | About 90 tokens/s | $0.60 / $1.80 |
| caramel-reason-120b | Hard multi-step reasoning | 200,000 | 16,384 (incl. reasoning) | About 1.2 s (low effort) | About 60 tokens/s | $2.50 / $10.00 |
| caramel-coder-34b | Code generation and review | 65,536 | 8,192 | Not published | Not published | See https://caramel.example/pricing |
| caramel-vision-34b | Image input (preview) | 65,536 | 4,096 | Not published | Not published | See https://caramel.example/pricing |
| caramel-embed-v2 | Embeddings | 8,192 input | Not applicable | Not applicable | Not applicable | See https://caramel.example/pricing |

Latency figures are p50 values in us-east for prompts under 2,000 tokens.

### Decision guide by task

- **Classification, routing, tagging, short extraction:** caramel-swift-8b.
- **Chatbots, support assistants, drafting, summarizing long documents:** caramel-core-70b.
- **Math, logic, planning, complex analysis:** caramel-reason-120b, with `reasoning_effort` set to `low`, `medium` (default) or `high`.
- **Writing, reviewing or explaining code:** caramel-coder-34b.
- **Questions about screenshots, charts or photos:** caramel-vision-34b (preview, not covered by the SLA).
- **Semantic search and similarity:** caramel-embed-v2.

### Decision guide by constraint

**"My prompt is very long."** Check the context window: caramel-swift-8b holds 32,768 tokens, caramel-coder-34b and caramel-vision-34b hold 65,536, caramel-core-70b holds 131,072, and caramel-reason-120b holds 200,000. A prompt that does not fit returns 422 `context_length_exceeded`.

**"I need long answers."** Max output is 4,096 tokens on caramel-swift-8b and caramel-vision-34b, 8,192 on caramel-core-70b and caramel-coder-34b, and 16,384 on caramel-reason-120b (including reasoning tokens). The default `max_tokens` is 1024 on all models.

**"I need the first token in under a second."** Use caramel-swift-8b (about 150 ms) or caramel-core-70b (about 350 ms), and stream with `stream: true`. caramel-reason-120b starts at about 1.2 s even at low effort.

**"I need the lowest cost."** caramel-swift-8b has the lowest listed prices. For any model with listed prices, prompt caching bills cached input at 25% of the input price, and the Batch API gives a 50% discount on input and output.

**"I need high rate limits."** caramel-reason-120b has one fifth of the usage tier rate limits (for example, 100 requests per minute and 100,000 tokens per minute on Developer, compared with 500 and 500,000 for other models). For high-throughput workloads, prefer caramel-swift-8b or caramel-core-70b.

**"I need an uptime guarantee."** The SLA (99.5% on Scale, 99.9% on Enterprise) does not cover preview models, so caramel-vision-34b is excluded.

### A practical selection process

1. Collect a set of real examples of the inputs your application will see, with good expected answers.
2. Run them on caramel-core-70b and review quality.
3. Run them on caramel-swift-8b. If quality is still acceptable, use it for lower latency and cost.
4. If caramel-core-70b fails on the hard cases, test caramel-reason-120b on just those cases, starting with `reasoning_effort: "low"`.
5. Compare `usage` token counts per request to estimate cost with the listed prices.

### Mixing models

Many applications use more than one model: caramel-swift-8b to classify or route a request, caramel-core-70b to answer it, and caramel-reason-120b only for the hard cases. Rate limits are per project and per model, so each model has its own limits.

Related sections: 8 Model catalog overview; 33 Latency optimization; 36 Pricing; 29 Rate limits and usage tiers.

## 14. Model lifecycle: deprecation and retirement

This section explains the Caramel AI model lifecycle policy, how deprecation and retirement work, the caramel-core-v1 retirement timeline, the 404 `model_retired` error, and how to migrate to caramel-core-70b.

### Lifecycle stages

| Stage | What it means |
|---|---|
| Preview | The model is available for testing but is not covered by the SLA. caramel-vision-34b is in preview. |
| Generally available | The model is fully supported. caramel-reason-120b became generally available on 2026-02-10. |
| Deprecated | The model still works but has a planned retirement date. Plan your migration. |
| Retired | The model no longer serves requests. Requests return 404 `model_retired`. |

### Deprecation policy

- Caramel AI gives at least 90 days notice before retiring a model.
- Notice is sent by email and published in the changelog.
- Deprecated models keep working until the retirement date.
- After the retirement date, requests to the model return HTTP 404 with type `not_found_error` and code `model_retired`.

### caramel-core-v1 timeline

| Date | Event |
|---|---|
| 2026-07-01 | caramel-core-v1 deprecated |
| 2026-12-31 | caramel-core-v1 retired; requests return 404 `model_retired` |

The migration target for caramel-core-v1 is caramel-core-70b.

"Will my caramel-core-v1 requests keep working until the end of the year?" Yes. Deprecated models keep working until the retirement date, 2026-12-31. After that, every request with `"model": "caramel-core-v1"` fails with 404 `model_retired`. Do not retry these errors: the recommended retry policy says never retry 404.

### Migrating from caramel-core-v1 to caramel-core-70b

1. **Find every place that uses the old id.** Search your code, configuration files and environment variables for `caramel-core-v1`. Also check batch input files and any stored request templates.
2. **Change the model id** to `caramel-core-70b`, or to the alias `caramel-core-latest`, which points to caramel-core-70b.
3. **Check limits.** caramel-core-70b has a 131,072-token context window and a max output of 8,192 tokens. A `max_tokens` above 8,192 returns 422 `max_tokens_too_large`.
4. **Re-test prompts.** Run a set of real inputs and compare answers. A newer model can follow instructions differently, so adjust system prompts if needed.
5. **Check cost.** caramel-core-70b costs $0.60 input, $1.80 output and $0.15 cached input per 1 million tokens.
6. **Deploy before 2026-12-31.**

Example change in a request:

```diff
- "model": "caramel-core-v1",
+ "model": "caramel-core-70b",
```

Example change in Spring AI configuration:

```properties
spring.ai.openai.chat.options.model=caramel-core-70b
```

### Detecting retired models in your code

Handle 404 `model_retired` separately from other errors and alert your team, because it means a configuration change is needed, not a retry:

```python
import caramel

client = caramel.Client()
try:
    client.chat.completions.create(
        model="caramel-core-v1",
        messages=[{"role": "user", "content": "Hi"}],
    )
except Exception as err:
    # Inspect the error body: {"error": {"type": "not_found_error", "code": "model_retired", ...}}
    print("Request failed:", err)
```

You can also call `GET /v1/models` to list available models and `GET /v1/models/{id}` to check a specific model id before deploying.

### The legacy completions endpoint

The lifecycle policy also applies to endpoints. `POST /v1/completions`, the legacy text completions endpoint, is deprecated and still supported until 2027-06-30. Move to `POST /v1/chat/completions`.

### Staying informed

- Watch for deprecation emails sent to your organization.
- Read the changelog at https://docs.caramel.example.
- Subscribe to https://status.caramel.example by email, RSS or webhook for incident updates.
- Pin the dated API version with `Caramel-Version: 2026-09-01` to keep response behavior stable while you migrate.

Related sections: 8 Model catalog overview; 10 caramel-core-70b; 24 OpenAI compatibility and migration; 43 Changelog 2026.

## 15. Chat completions request reference

This section explains the request body, headers and parameter limits of the Caramel AI chat completions endpoint, `POST /v1/chat/completions`, which is the main endpoint of the Caramel Inference API.

### Endpoint and base URLs

Send chat requests as JSON to `POST /v1/chat/completions` under your project's regional base URL:

| Region | Base URL |
|---|---|
| us-east (Virginia, default) | https://api.caramel.example/v1 |
| eu-west (Frankfurt) | https://eu-west.api.caramel.example/v1 |
| ap-south (Mumbai) | https://ap-south.api.caramel.example/v1 |

A project has one home region. If you call another region's URL with that project's key, the API returns 403 `region_mismatch`.

### Request headers

| Header | Required | Purpose |
|---|---|---|
| `Authorization: Bearer <key>` | yes | An API key with the `inference` or `full` scope |
| `Content-Type: application/json` | yes | The body is JSON |
| `Idempotency-Key` | no | Makes POST retries safe; keys are stored 24 hours |
| `Caramel-Version` | no | Pins behavior to a dated API version; the latest is `2026-09-01` |

If you reuse an `Idempotency-Key` with a different request body, the API returns 409 `idempotency_conflict`. The maximum request body is 10 MB. A larger body returns 413 `payload_too_large`.

### Request body fields

| Field | Type | Default | Rules |
|---|---|---|---|
| `model` | string | required | For example `caramel-core-70b`. The alias `caramel-core-latest` points to caramel-core-70b. |
| `messages` | array | required | Each message has a `role`: `system`, `user`, `assistant` or `tool` |
| `max_tokens` | integer | 1024 | Cannot exceed the model's max output |
| `temperature` | number | 0.7 | Range 0 to 2 |
| `top_p` | number | 1.0 | Range 0 to 1 |
| `stop` | string or array | none | Up to 4 stop sequences |
| `stream` | boolean | false | `true` returns server-sent events |
| `stream_options` | object | none | `{"include_usage": true}` adds usage to the final chunk |
| `seed` | integer | none | Best-effort determinism, not a guarantee |
| `response_format` | object | `{"type":"text"}` | Also `{"type":"json_object"}` or `{"type":"json_schema","json_schema":{...}}` |
| `tools` | array | none | Up to 128 tools |
| `tool_choice` | string or object | none | `auto`, `none`, `required`, or `{"type":"function","function":{"name":"..."}}` |
| `reasoning_effort` | string | `medium` | `low`, `medium` or `high`; only for caramel-reason-120b |
| `user` | string | none | Your own end-user id, used for abuse monitoring |

### Example request

```bash
curl https://api.caramel.example/v1/chat/completions \
  -H "Authorization: Bearer $CARAMEL_API_KEY" \
  -H "Content-Type: application/json" \
  -H "Idempotency-Key: 7c1d9e4a-order-summary-001" \
  -d '{
    "model": "caramel-core-70b",
    "messages": [
      {"role": "system", "content": "You are a concise support assistant."},
      {"role": "user", "content": "How do I rotate an API key?"}
    ],
    "max_tokens": 300,
    "temperature": 0.3,
    "stop": ["\n\nUser:"],
    "user": "customer-4821"
  }'
```

### Choosing max_tokens

`max_tokens` defaults to 1024 and cannot be larger than the model's max output:

| Model | Context window | Max output |
|---|---|---|
| caramel-swift-8b | 32,768 tokens | 4,096 |
| caramel-core-70b | 131,072 tokens | 8,192 |
| caramel-reason-120b | 200,000 tokens | 16,384 (including reasoning tokens) |
| caramel-coder-34b | 65,536 tokens | 8,192 |
| caramel-vision-34b (preview) | 65,536 tokens | 4,096 |

A `max_tokens` value above the model's max output returns 422 `max_tokens_too_large`. A prompt that does not fit in the context window returns 422 `context_length_exceeded`. Shorten the conversation history or move to a model with a larger context window.

Keep `max_tokens` close to what you actually need. Tokens-per-minute (TPM) limits count prompt tokens plus `max_tokens` when the request is admitted, and the count is corrected after completion. A very large `max_tokens` can therefore trigger 429 `rate_limit_exceeded` even when replies are short.

### Common request errors

- "Why do I get 400 for temperature 2.5?" Values outside the allowed range return 400 `invalid_parameter`. `temperature` must be 0 to 2 and `top_p` must be 0 to 1.
- A body without `model` or `messages` returns 400 `missing_parameter`. A body that is not valid JSON returns 400 `invalid_json`.
- A misspelled model id returns 404 `model_not_found`.
- `caramel-core-v1` was deprecated on 2026-07-01 and is retired on 2026-12-31. After retirement it returns 404 `model_retired`. Migrate to caramel-core-70b.
- A key with only the `read_usage` scope returns 403 `insufficient_scope`. A model that is not available to your project returns 403 `model_not_enabled`.
- Errors in the 400, 401, 403, 404 and 422 range should not be retried unchanged. Requests that fail with 4xx or 5xx are not billed.

Related sections: 7 API conventions; 16 Chat completions response reference and finish reasons; 17 Streaming responses; 31 Error codes reference.

## 16. Chat completions response reference and finish reasons

This section describes the JSON response returned by the Caramel AI chat completions endpoint (`POST /v1/chat/completions`) for non-streaming requests, including the `usage` object, the response headers and every `finish_reason` value.

### Response shape

A successful non-streaming request returns HTTP 200 with a body like this:

```json
{
  "id": "chatcmpl-8f3a2c71",
  "object": "chat.completion",
  "created": 1795824000,
  "model": "caramel-core-70b",
  "choices": [
    {
      "message": {
        "role": "assistant",
        "content": "Create a new key in Console, deploy it, then revoke the old key."
      },
      "finish_reason": "stop"
    }
  ],
  "usage": {
    "prompt_tokens": 412,
    "completion_tokens": 96,
    "reasoning_tokens": 0,
    "cached_tokens": 0,
    "total_tokens": 508
  }
}
```

| Field | Meaning |
|---|---|
| `id` | Unique id of this completion |
| `object` | Always `"chat.completion"` for non-streaming responses |
| `created` | Unix timestamp (seconds) when the completion was created |
| `model` | The model that served the request |
| `choices[].message` | The assistant message: `content`, and `tool_calls` when the model requests tools |
| `choices[].finish_reason` | Why generation stopped (see the table below) |
| `usage` | Token counts used for billing |

### The usage object

| Field | Meaning |
|---|---|
| `prompt_tokens` | Input tokens, including system prompt, history and tool definitions |
| `completion_tokens` | Output tokens generated |
| `reasoning_tokens` | Reasoning tokens from caramel-reason-120b; 0 for other models |
| `cached_tokens` | Input tokens served from the prompt cache |
| `total_tokens` | Total tokens for the request |

`reasoning_tokens` was added to `usage` in dated API version `2026-09-01`. Send `Caramel-Version: 2026-09-01` to pin that behavior. Reasoning tokens are billed as output tokens. Cached input tokens are billed at 25% of the model's input price.

### Finish reasons

| `finish_reason` | What happened | What to do |
|---|---|---|
| `stop` | The model finished naturally or hit one of your `stop` sequences | Nothing; the answer is complete |
| `length` | Output reached `max_tokens` or the model's max output | Raise `max_tokens` (up to the model's max output) or ask for a shorter answer |
| `tool_calls` | The model wants you to run one or more tools | Read `message.tool_calls`, run the tools, send the results back |
| `content_filter` | The content filter blocked the output | Do not show partial output as a full answer; review the input against the Acceptable Use Policy |

"My answer is cut off mid-sentence." That almost always means `finish_reason` is `length`. The default `max_tokens` is 1024. The max output is 4,096 for caramel-swift-8b, 8,192 for caramel-core-70b and 16,384 for caramel-reason-120b (including reasoning tokens). With caramel-reason-120b, reasoning can use most of the budget, so a `length` finish with little visible content means you should raise `max_tokens` or lower `reasoning_effort`.

When `response_format` is `json_object` or `json_schema`, a `length` finish usually means the JSON is incomplete and will not parse. Check `finish_reason` before parsing.

### Response headers

Every response includes `X-Request-Id`. Log it, and include it in support tickets together with the timestamp (UTC), model and project id. Never send your API key to support.

Rate-limit headers are also returned:

- `X-RateLimit-Limit-Requests` and `X-RateLimit-Remaining-Requests`
- `X-RateLimit-Limit-Tokens` and `X-RateLimit-Remaining-Tokens`
- `X-RateLimit-Reset-Requests` and `X-RateLimit-Reset-Tokens` (seconds until reset)
- `Retry-After` (seconds) on 429 responses

### Test key responses

Requests made with a `crml_test_` key return real model output, but the response is marked `"test": true`. Test keys are free, only work with caramel-swift-8b and are limited to 10 requests per minute.

### Error responses

Failed requests return an error body instead of `choices`:

```json
{
  "error": {
    "type": "invalid_request_error",
    "code": "context_length_exceeded",
    "message": "The prompt does not fit in the model's context window.",
    "param": "messages",
    "request_id": "req_2b7f90c1"
  }
}
```

Requests that fail with 4xx or 5xx are not billed. Retry 408, 429, 500, 502, 503 and 504 with backoff. Do not retry 400, 401, 403, 404 or 422 without changing the request.

Related sections: 15 Chat completions request reference; 17 Streaming responses; 31 Error codes reference; 35 How billing works.

## 17. Streaming responses with server-sent events

This section explains how Caramel AI streaming works for chat completions: how to enable it, the server-sent events (SSE) wire format, keep-alive and idle timeouts, and how errors arrive after a stream has started.

### Enabling streaming

Set `"stream": true` in a `POST /v1/chat/completions` request. Add `"stream_options": {"include_usage": true}` if you want token usage in the final chunk. The response has `Content-Type: text/event-stream`, and tokens arrive as they are generated. Streaming is the best way to show the first token quickly. Typical time to first token is about 150 ms for caramel-swift-8b and about 350 ms for caramel-core-70b.

```bash
curl -N https://api.caramel.example/v1/chat/completions \
  -H "Authorization: Bearer $CARAMEL_API_KEY" \
  -H "Content-Type: application/json" \
  -d '{
    "model": "caramel-swift-8b",
    "stream": true,
    "stream_options": {"include_usage": true},
    "messages": [{"role": "user", "content": "Explain rate limits in one sentence."}]
  }'
```

### Wire format

Each event is a line starting with `data: ` followed by one chunk of JSON, then a blank line. The stream ends with `data: [DONE]`. Lines starting with a colon are comments. The server sends a `: keep-alive` comment every 15 seconds.

```text
data: {"id":"chatcmpl-5b1e","object":"chat.completion.chunk","created":1795824000,"model":"caramel-swift-8b","choices":[{"delta":{"role":"assistant","content":""},"finish_reason":null}]}

data: {"id":"chatcmpl-5b1e","object":"chat.completion.chunk","created":1795824000,"model":"caramel-swift-8b","choices":[{"delta":{"content":"Rate limits cap"},"finish_reason":null}]}

data: {"id":"chatcmpl-5b1e","object":"chat.completion.chunk","created":1795824000,"model":"caramel-swift-8b","choices":[{"delta":{"content":" requests and tokens per minute."},"finish_reason":null}]}

: keep-alive

data: {"id":"chatcmpl-5b1e","object":"chat.completion.chunk","created":1795824000,"model":"caramel-swift-8b","choices":[{"delta":{},"finish_reason":"stop"}]}

data: {"id":"chatcmpl-5b1e","object":"chat.completion.chunk","created":1795824000,"model":"caramel-swift-8b","choices":[],"usage":{"prompt_tokens":14,"completion_tokens":9,"reasoning_tokens":0,"cached_tokens":0,"total_tokens":23}}

data: [DONE]
```

### Parsing rules

- Read the body line by line. Only lines beginning with `data: ` carry data.
- Ignore lines beginning with `:`, including `: keep-alive`.
- Stop reading when you receive `data: [DONE]`.
- Append `choices[0].delta.content` to build the answer.
- caramel-reason-120b also sends `choices[0].delta.reasoning_content` before any `content`. Keep the two separate.
- The last content chunk carries the `finish_reason`: `stop`, `length`, `tool_calls` or `content_filter`.
- With `include_usage`, the usage object arrives in the final chunk before `[DONE]`.

### Idle timeout and keep-alive

The server closes a stream if no token is produced for 60 seconds (`stream_idle_timeout`). Keep-alive comments hold the connection open through proxies, but they are not tokens and do not reset the 60-second idle timer.

"My stream stops after 60 seconds." If the stream ends at 60 seconds with no new tokens, you hit the server idle timeout. That can happen with very long prompts or high reasoning effort. If the stream ends earlier, check the read timeout on your HTTP client, proxy or load balancer. It must tolerate gaps of at least 15 seconds between keep-alive lines.

Recommended client settings for streaming: connect timeout 10 seconds, first-token timeout 30 seconds, idle timeout 60 seconds. Non-streaming requests have a server-side maximum of 600 seconds and then return 504 `gateway_timeout`. For long generations, streaming is the recommended alternative.

### Errors after the stream starts

Errors that happen before the first byte are returned as a normal HTTP status with an error body, for example 429 or 401. Once streaming has begun, the HTTP status is already 200, so errors arrive as an event followed by `[DONE]`:

```text
data: {"error": {"type": "overloaded_error", "code": "model_overloaded", "message": "The model is temporarily overloaded. Please retry.", "request_id": "req_9d04e6aa"}}

data: [DONE]
```

Always check each chunk for an `error` key. Show the partial answer as incomplete, and offer a retry for retryable types such as `overloaded_error` or `api_error`.

### Concurrency limits and billing

Concurrent stream limits are set per project and per model: Free 2, Developer 20 (raised from 10 on 2026-10-12), Scale 100 and Enterprise custom. Limits for caramel-reason-120b are one fifth of these table values. Opening too many streams at once returns 429 `concurrency_limit_exceeded`. Close streams you no longer read.

If your client cancels a stream, you are billed for the tokens generated up to the cancellation.

Related sections: 16 Chat completions response reference and finish reasons; 18 Reasoning output; 30 Handling 429 errors and retries; 32 Timeouts.

## 18. Reasoning output with caramel-reason-120b

This section explains how Caramel AI reasoning output works with caramel-reason-120b: the `reasoning_effort` parameter, the `reasoning_content` stream field, the token budget, reasoning billing and timeouts.

### About the reasoning model

caramel-reason-120b became generally available on 2026-02-10. It works through a problem step by step before it writes the final answer. It has a 200,000-token context window and a max output of 16,384 tokens, and that max output includes reasoning tokens. Typical output speed is about 60 tokens per second. Use it for multi-step math, planning, complex debugging and analysis where accuracy matters more than speed. For everyday chat, caramel-core-70b is the recommended default.

### The reasoning_effort parameter

`reasoning_effort` accepts `low`, `medium` or `high`. The default is `medium`. The parameter applies only to caramel-reason-120b.

| Effort | Time to first token | Use it for |
|---|---|---|
| `low` | about 1.2 seconds (p50, us-east, prompt under 2,000 tokens) | Quick checks, simple multi-step questions |
| `medium` (default) | between low and high | Most reasoning tasks |
| `high` | several seconds | Hard problems where accuracy matters most |

Higher effort usually produces more reasoning tokens. That means more latency, more output-token cost and a larger share of your `max_tokens` budget. Lowering `reasoning_effort` is one of the main ways to reduce latency with this model.

```json
{
  "model": "caramel-reason-120b",
  "reasoning_effort": "high",
  "max_tokens": 8000,
  "stream": true,
  "messages": [
    {"role": "user", "content": "A job runs every 14 minutes starting 09:05 UTC. When is the first run after 17:00 UTC?"}
  ]
}
```

### Streaming reasoning_content

When streaming, caramel-reason-120b sends `choices[0].delta.reasoning_content` chunks first, then `choices[0].delta.content` chunks with the final answer:

```text
data: {"id":"chatcmpl-r71","object":"chat.completion.chunk","created":1795824000,"model":"caramel-reason-120b","choices":[{"delta":{"reasoning_content":"From 09:05, add multiples of 14 minutes..."},"finish_reason":null}]}

data: {"id":"chatcmpl-r71","object":"chat.completion.chunk","created":1795824000,"model":"caramel-reason-120b","choices":[{"delta":{"content":"The first run after 17:00 UTC is at 17:01 UTC."},"finish_reason":null}]}

data: {"id":"chatcmpl-r71","object":"chat.completion.chunk","created":1795824000,"model":"caramel-reason-120b","choices":[{"delta":{},"finish_reason":"stop"}]}

data: [DONE]
```

Build the reasoning text and the answer text in separate buffers. Many products hide the reasoning or show it in a collapsed panel, and only treat `content` as the answer. The stream still uses `: keep-alive` comments every 15 seconds and ends with `data: [DONE]`.

### Token budget and "empty" answers

The 16,384-token max output includes reasoning tokens, so reasoning and the final answer share one budget. The default `max_tokens` is 1024, which is often too small for this model. "I get `finish_reason: length` and almost no answer." That means the reasoning used up the budget. Raise `max_tokens` (up to 16,384) or lower `reasoning_effort`.

The response `usage` object reports `reasoning_tokens` separately from the other counts. That field was added in API version `2026-09-01`.

### Billing

Reasoning tokens are billed as output tokens. Prices for caramel-reason-120b, in USD per 1 million tokens:

| Input | Output (including reasoning) | Cached input |
|---|---|---|
| $2.50 | $10.00 | $0.625 |

A long reasoning trace can cost more than the visible answer. Watch `usage.reasoning_tokens` in Console → Usage or in your logs. For offline workloads, the Batch API gives a 50% discount on input and output.

### Rate limits and timeouts

Rate limits for caramel-reason-120b are one fifth of the usage tier table values. On the Developer tier, for example, that is 100 RPM and 100,000 TPM.

Recommended client settings: connect timeout 10 seconds; read timeout 300 seconds for non-streaming requests with `reasoning_effort: "high"` (120 seconds is the general non-streaming recommendation). Non-streaming requests that run longer than 600 seconds return 504 `gateway_timeout`. Streaming avoids long silent waits, because reasoning tokens arrive as they are produced. The stream closes if no token is produced for 60 seconds.

Related sections: 11 caramel-reason-120b; 13 Choosing the right model; 17 Streaming responses; 33 Latency optimization.

## 19. Structured outputs and JSON mode

This section explains how to get machine-readable JSON from the Caramel AI chat completions endpoint using the `response_format` parameter, with either JSON mode (`json_object`) or structured outputs (`json_schema`).

### The three response formats

| `response_format` | Output |
|---|---|
| `{"type":"text"}` (default) | Free-form text |
| `{"type":"json_object"}` | A valid JSON object, with no schema enforced |
| `{"type":"json_schema","json_schema":{...}}` | JSON that follows the schema you supply |

The `json_schema` response format became generally available in dated API version `2026-09-01`. Send the header `Caramel-Version: 2026-09-01` to pin that behavior.

### JSON mode

JSON mode guarantees syntactically valid JSON, but it does not enforce field names or types. Describe the shape you want in the system message.

```bash
curl https://api.caramel.example/v1/chat/completions \
  -H "Authorization: Bearer $CARAMEL_API_KEY" \
  -H "Content-Type: application/json" \
  -d '{
    "model": "caramel-core-70b",
    "response_format": {"type": "json_object"},
    "temperature": 0.2,
    "messages": [
      {"role": "system", "content": "Reply with a JSON object with keys category and urgency."},
      {"role": "user", "content": "Our production calls return 503 since 10:00 UTC."}
    ]
  }'
```

Example `choices[0].message.content`:

```json
{"category": "availability", "urgency": "high"}
```

The JSON arrives as a string in `message.content`. Parse it in your code.

### Structured outputs with json_schema

Use `json_schema` when downstream code depends on exact fields. Provide a name and a JSON Schema:

```json
{
  "model": "caramel-core-70b",
  "messages": [
    {"role": "system", "content": "Classify the support ticket."},
    {"role": "user", "content": "I was charged twice on my November invoice."}
  ],
  "response_format": {
    "type": "json_schema",
    "json_schema": {
      "name": "ticket_triage",
      "schema": {
        "type": "object",
        "properties": {
          "category": {"type": "string", "enum": ["billing", "api_error", "rate_limit", "other"]},
          "urgency": {"type": "string", "enum": ["low", "medium", "high"]},
          "summary": {"type": "string"}
        },
        "required": ["category", "urgency", "summary"]
      }
    }
  }
}
```

Response content:

```json
{"category": "billing", "urgency": "medium", "summary": "Customer reports a duplicate charge on the November invoice."}
```

A schema that is not valid returns 400 `invalid_parameter`, and the error's `param` field points to `response_format`.

### Python SDK example

```python
import json
import caramel

client = caramel.Client()  # reads CARAMEL_API_KEY

resp = client.chat.completions.create(
    model="caramel-core-70b",
    messages=[{"role": "user", "content": "List three causes of 429 errors as JSON with key causes."}],
    response_format={"type": "json_object"},
    max_tokens=400,
)

choice = resp.choices[0]
if choice.finish_reason == "stop":
    data = json.loads(choice.message.content)
else:
    raise RuntimeError(f"Incomplete output: {choice.finish_reason}")
```

### Always check finish_reason before parsing

- `stop`: the JSON is complete. Parse it.
- `length`: output hit `max_tokens` (default 1024) or the model's max output, so the JSON is probably truncated. Raise `max_tokens` or ask for fewer items.
- `content_filter`: the output was blocked. Do not parse it.
- `tool_calls`: the model chose a tool instead of answering. Handle the tool call first.

"My JSON parse fails at the end of the string." That is usually a `length` finish, not a model bug.

### Tips for reliable structured output

- Use a low `temperature`, such as 0 to 0.3, for extraction and classification. The allowed range is 0 to 2 and the default is 0.7.
- Keep schemas small and flat. Use `enum` for fixed categories.
- Validate the parsed object in your code anyway, especially before writing it to a database.
- Put the schema instructions and fixed examples at the start of the prompt. A stable prefix of at least 1,024 tokens can be served from the prompt cache at 25% of the input price.
- For large offline extraction jobs, send the same `response_format` through the Batch API for a 50% discount.

Related sections: 15 Chat completions request reference; 16 Chat completions response reference and finish reasons; 20 Tool calling; 25 Python SDK.

## 20. Tool calling (function calling)

This section explains how Caramel AI tool calling (also called function calling) works in the chat completions endpoint: how to define tools, control `tool_choice`, read `tool_calls` and send tool results back to the model.

### How tool calling works

The model never runs your code. It asks you to run a function, and you send back the result:

1. Send `messages` plus a `tools` array that describes your functions.
2. If the model decides to use a tool, the response has `finish_reason: "tool_calls"` and `choices[0].message.tool_calls`.
3. Run each requested function in your own code.
4. Append the assistant message and one `tool` role message per call, then call the endpoint again.
5. Repeat until `finish_reason` is `stop`.

### Defining tools

A request can include up to 128 tools. Each tool has a name, a description and a JSON Schema for its parameters:

```json
{
  "model": "caramel-core-70b",
  "messages": [
    {"role": "user", "content": "What is the status of order 55102?"}
  ],
  "tools": [
    {
      "type": "function",
      "function": {
        "name": "get_order_status",
        "description": "Look up the shipping status of a customer order by order number.",
        "parameters": {
          "type": "object",
          "properties": {
            "order_id": {"type": "string", "description": "The order number"}
          },
          "required": ["order_id"]
        }
      }
    }
  ],
  "tool_choice": "auto"
}
```

More than 128 tools in one request returns 400 `invalid_parameter`.

### Controlling tool_choice

| `tool_choice` | Behavior |
|---|---|
| `"auto"` | The model decides whether to call a tool or answer directly |
| `"none"` | The model must not call tools and answers in text |
| `"required"` | The model must call at least one tool |
| `{"type":"function","function":{"name":"get_order_status"}}` | The model must call that specific function |

Use `"required"` or a named function when your workflow always needs a tool step, for example a router or a data-extraction step. Use `"none"` on the final turn if you want a plain-text summary.

### Reading the tool call

```json
{
  "id": "chatcmpl-t42",
  "object": "chat.completion",
  "created": 1795824000,
  "model": "caramel-core-70b",
  "choices": [
    {
      "message": {
        "role": "assistant",
        "content": null,
        "tool_calls": [
          {
            "id": "call_01",
            "type": "function",
            "function": {
              "name": "get_order_status",
              "arguments": "{\"order_id\": \"55102\"}"
            }
          }
        ]
      },
      "finish_reason": "tool_calls"
    }
  ],
  "usage": {"prompt_tokens": 186, "completion_tokens": 21, "reasoning_tokens": 0, "cached_tokens": 0, "total_tokens": 207}
}
```

`function.arguments` is a JSON string. Parse it and validate it before you use it. `tool_calls` is an array, so handle every entry.

### Sending results back

Append the assistant message exactly as you received it, then a `tool` message for each call with the matching `tool_call_id`:

```json
{
  "model": "caramel-core-70b",
  "messages": [
    {"role": "user", "content": "What is the status of order 55102?"},
    {"role": "assistant", "content": null, "tool_calls": [
      {"id": "call_01", "type": "function", "function": {"name": "get_order_status", "arguments": "{\"order_id\": \"55102\"}"}}
    ]},
    {"role": "tool", "tool_call_id": "call_01", "content": "{\"status\": \"shipped\", \"carrier\": \"ground\"}"}
  ],
  "tools": [ "...same tools as before..." ]
}
```

The model then answers in text, for example "Order 55102 has shipped by ground carrier," with `finish_reason: "stop"`.

### Python SDK loop

```python
import json
import caramel

client = caramel.Client()  # reads CARAMEL_API_KEY

def get_order_status(order_id: str) -> dict:
    return {"status": "shipped", "carrier": "ground"}

tools = [...]  # the same tool definitions as in the JSON request above
messages = [{"role": "user", "content": "What is the status of order 55102?"}]

while True:
    resp = client.chat.completions.create(
        model="caramel-core-70b", messages=messages, tools=tools, tool_choice="auto"
    )
    msg = resp.choices[0].message
    if resp.choices[0].finish_reason != "tool_calls":
        print(msg.content)
        break
    messages.append(msg)
    for call in msg.tool_calls:
        args = json.loads(call.function.arguments)
        result = get_order_status(**args)
        messages.append({"role": "tool", "tool_call_id": call.id, "content": json.dumps(result)})
```

### Good practices

- Write clear tool descriptions. The model picks tools based on the name and description.
- Treat arguments as untrusted input. Check permissions and value ranges before you act, especially for tools that change data or spend money.
- Limit the number of loop iterations so a confused model cannot loop forever.
- Tool definitions are sent with every request and count as input. Keep them identical and in the same order so the prompt prefix stays stable for prompt caching. Prefixes of at least 1,024 tokens are cached automatically.
- Do not use tools to invent account data. If a tool fails, return an error message in the `tool` content so the model can tell the user.

Related sections: 15 Chat completions request reference; 16 Chat completions response reference and finish reasons; 19 Structured outputs and JSON mode; 25 Python SDK.

## 21. Embeddings API

This section explains the Caramel AI embeddings API, `POST /v1/embeddings`, which turns text into vectors with the caramel-embed-v2 model for semantic search, clustering, classification and retrieval.

### Model and limits

| Property | Value |
|---|---|
| Model | `caramel-embed-v2` |
| Input | A string, or an array of up to 256 strings |
| Max length per input | 8,192 tokens |
| `dimensions` | 256, 512 or 1024 (default 1024) |
| `encoding_format` | `float` (default) or `base64` |
| Normalization | Vectors are L2-normalized |

Prices for caramel-embed-v2 are not listed in the docs. See https://caramel.example/pricing for current embedding prices.

### Example request

```bash
curl https://api.caramel.example/v1/embeddings \
  -H "Authorization: Bearer $CARAMEL_API_KEY" \
  -H "Content-Type: application/json" \
  -d '{
    "model": "caramel-embed-v2",
    "input": [
      "How do I rotate an API key?",
      "Keys can be revoked in Console under Project Settings."
    ],
    "dimensions": 512
  }'
```

### Example response

```json
{
  "object": "list",
  "model": "caramel-embed-v2",
  "data": [
    {"object": "embedding", "index": 0, "embedding": [0.0213, -0.0447, 0.0089, "..."]},
    {"object": "embedding", "index": 1, "embedding": [0.0175, -0.0391, 0.0122, "..."]}
  ],
  "usage": {"prompt_tokens": 19, "total_tokens": 19}
}
```

Each item in `data` has the same `index` as its input string, so you can match vectors to inputs even when you send a batch of up to 256 strings.

### Choosing dimensions

- 1024 (default): best quality. Use it unless storage or memory is a constraint.
- 512 or 256: smaller vectors, so you need less storage and get faster search, with some loss of quality.

Pick one value and use it everywhere. Vectors with different dimensions cannot be compared. If you change `dimensions` later, re-embed your whole corpus.

### Similarity search

caramel-embed-v2 vectors are L2-normalized (length 1). For normalized vectors, cosine similarity equals the dot product, so you can use the faster dot-product or inner-product index in your vector database. Euclidean distance gives the same ranking.

### Chunking long documents

"I get an error when embedding a whole PDF." Each input can be at most 8,192 tokens. Split long documents into chunks before you embed them:

- Split on headings or paragraphs instead of fixed character counts when you can.
- Keep each chunk well under 8,192 tokens so every chunk covers one topic.
- Store the source document id and section title with each vector so answers can cite their source.
- Embed queries and documents with the same model and the same `dimensions`.

### base64 encoding

`"encoding_format": "base64"` returns each embedding as a base64 string of float values instead of a JSON array. This makes responses smaller and parsing faster for large batches. Decode it into a float array before storing it.

### SDK and framework usage

The embeddings endpoint accepts OpenAI-style requests at https://api.caramel.example/v1, so OpenAI-compatible clients work. With Spring AI's OpenAI starter, set:

```properties
spring.ai.openai.base-url=https://api.caramel.example
spring.ai.openai.api-key=${CARAMEL_API_KEY}
spring.ai.openai.embedding.options.model=caramel-embed-v2
```

### Rate limits and errors

Embedding requests count against your project's per-model rate limits. On the Free tier that is 20 RPM and 40,000 TPM, and on the Developer tier 500 RPM and 500,000 TPM. Send arrays of up to 256 strings per request to make fewer requests. A key needs the `inference` or `full` scope. A `read_usage` key returns 403 `insufficient_scope`. Retry 429 and 5xx errors with exponential backoff, and always honor `Retry-After`.

Related sections: 12 caramel-coder-34b, caramel-vision-34b and caramel-embed-v2; 24 OpenAI compatibility and migration; 29 Rate limits and usage tiers; 36 Pricing.

## 22. Batch API

This section explains the Caramel AI Batch API, which runs large sets of chat requests asynchronously within 24 hours at a 50% discount on input and output tokens.

### When to use the Batch API

Use batches for work that does not need an immediate answer: nightly classification, bulk summarization, evaluation runs, data extraction or backfills. Do not use it for interactive chat.

| Property | Value |
|---|---|
| Discount | 50% on input and output tokens |
| Completion window | `"24h"`; results within 24 hours, and most batches finish in under 2 hours |
| Max file size | 50,000 requests or 200 MB per file |
| Rate limits | Batch requests do not count against your RPM or TPM limits |
| Result retention | 30 days |

### Step 1: write a JSONL file

Each line is one request. Give each line a unique `custom_id` so you can match results to inputs:

```text
{"custom_id": "ticket-0001", "method": "POST", "url": "/v1/chat/completions", "body": {"model": "caramel-core-70b", "max_tokens": 200, "messages": [{"role": "user", "content": "Classify: my invoice is wrong"}]}}
{"custom_id": "ticket-0002", "method": "POST", "url": "/v1/chat/completions", "body": {"model": "caramel-core-70b", "max_tokens": 200, "messages": [{"role": "user", "content": "Classify: 429 errors since noon"}]}}
```

The `body` uses the same fields as a normal chat completions request.

### Step 2: upload the file

Upload with `POST /v1/files` and purpose `batch`:

```bash
curl https://api.caramel.example/v1/files \
  -H "Authorization: Bearer $CARAMEL_API_KEY" \
  -F purpose=batch \
  -F file=@requests.jsonl
```

The response includes a file id, which you need in the next step.

### Step 3: create the batch

```bash
curl https://api.caramel.example/v1/batches \
  -H "Authorization: Bearer $CARAMEL_API_KEY" \
  -H "Content-Type: application/json" \
  -d '{
    "input_file_id": "file_7a21c3",
    "endpoint": "/v1/chat/completions",
    "completion_window": "24h"
  }'
```

### Step 4: check status and get results

- `GET /v1/batches/{id}` returns the batch object with its current status and, when finished, a reference to the results.
- `POST /v1/batches/{id}/cancel` cancels a batch you no longer need.
- An unknown batch id returns 404 `batch_not_found`.

Poll every few minutes rather than every second. Batch results are kept for 30 days, so download and store them before then.

### Pricing example

The Batch API charges 50% of the standard input and output price. For caramel-core-70b, the standard price is $0.60 input and $1.80 output per 1 million tokens, so batch requests cost $0.30 input and $0.90 output per 1 million tokens. For caramel-swift-8b ($0.10 input, $0.30 output) and caramel-reason-120b ($2.50 input, $10.00 output), the same 50% discount applies. Prices for caramel-coder-34b, caramel-vision-34b and caramel-embed-v2 are on https://caramel.example/pricing.

### Common questions

- "My batch is not done after 3 hours." The window is 24 hours. Most batches finish in under 2 hours, but that is not guaranteed. Plan downstream jobs around the 24-hour window.
- "Will a batch cause 429 errors in my live app?" No. Batch requests do not count against RPM or TPM, so a large batch does not use up your real-time limits.
- "My file has 80,000 lines." Split it into files of at most 50,000 requests and at most 200 MB each, and create one batch per file.
- "Can I use an Idempotency-Key when creating a batch?" Yes. `Idempotency-Key` works on POST requests and is stored for 24 hours, which protects you from creating duplicate batches after a network error.

### Keys and regions

Creating batches and uploading files needs a key with the `inference` or `full` scope. Use your project's home-region base URL, for example https://eu-west.api.caramel.example/v1 for an eu-west project. The wrong region returns 403 `region_mismatch`.

Related sections: 23 Prompt caching; 29 Rate limits and usage tiers; 35 How billing works; 36 Pricing.

## 23. Prompt caching

This section explains Caramel AI prompt caching, an automatic feature that bills repeated prompt prefixes at 25% of the normal input price and reduces latency, with no code changes.

### How it works

Prompt caching launched on 2026-04-02 and is always on. When a request starts with the same prompt prefix as a recent request, the cached part is reused instead of processed again.

| Property | Value |
|---|---|
| Activation | Automatic; no parameter or code change needed |
| Minimum prefix | 1,024 tokens of identical prompt prefix |
| Cache lifetime | 5 minutes, refreshed on each cache hit |
| Supported models | caramel-swift-8b, caramel-core-70b, caramel-reason-120b |
| Billing | Cached input billed at 25% of the input price |
| Visibility | `usage.cached_tokens` in each response |

### Cached input prices

Prices are in USD per 1 million tokens:

| Model | Input | Cached input | Output |
|---|---|---|---|
| caramel-swift-8b | $0.10 | $0.025 | $0.30 |
| caramel-core-70b | $0.60 | $0.15 | $1.80 |
| caramel-reason-120b | $2.50 | $0.625 | $10.00 |

Output tokens are never discounted by caching. Only the matching input prefix is.

### Checking for cache hits

Look at `usage.cached_tokens` in the response, or in the final streaming chunk when you send `stream_options: {"include_usage": true}`:

```json
"usage": {
  "prompt_tokens": 3200,
  "completion_tokens": 150,
  "reasoning_tokens": 0,
  "cached_tokens": 2048,
  "total_tokens": 3350
}
```

Here 2,048 of the input tokens came from the cache and were billed at the cached rate.

### Designing prompts for cache hits

The cache matches identical prefixes, so order matters. Put content that stays the same first and content that changes last:

1. System prompt and persona
2. Tool definitions, in a fixed order
3. Long reference text or few-shot examples
4. Conversation history
5. The new user message

A timestamp, request id or user name at the very top of the system prompt changes the prefix on every call and prevents cache hits. Move dynamic values to the end of the prompt.

### Common questions

- "Why is `cached_tokens` always 0?" Your shared prefix is shorter than 1,024 tokens, something early in the prompt changes on every request, or more than 5 minutes passed between requests. Also check the model: caching works on caramel-swift-8b, caramel-core-70b and caramel-reason-120b.
- "Do I need to enable caching?" No. It is automatic and needs no code change.
- "How long does the cache last?" 5 minutes, and each hit refreshes it. A steady stream of requests keeps a prefix cached.
- "Does caching change the answer?" Caching reuses processing of the prefix. Your parameters, such as `temperature`, still control generation.

### Cost example

A support bot on caramel-core-70b sends a 4,000-token system prompt and knowledge block with every request. Without cache hits, 1 million such prompt tokens cost $0.60. When those tokens are served from cache, they cost $0.15, which is 25% of the input price. Multi-turn chats benefit too, because each turn repeats the earlier history as a prefix.

### Latency benefit

Cached prefixes do not have to be processed again, which helps time to first token on long prompts. The latency guidance recommends keeping stable prompt prefixes of at least 1,024 tokens. Combine this with streaming, the closest region and reused HTTP connections (keep-alive) for the fastest responses.

Related sections: 16 Chat completions response reference and finish reasons; 33 Latency optimization; 35 How billing works; 36 Pricing.

## 24. OpenAI compatibility and migrating from other providers

This section explains Caramel AI's OpenAI-compatible API, which lets existing OpenAI SDK code and Spring AI's OpenAI starter call the Caramel Inference API by changing only the base URL, API key and model name.

### What is compatible

The chat completions endpoint and the embeddings endpoint accept OpenAI-style requests at the base URL https://api.caramel.example/v1. Request and response shapes use the same field names: `messages`, `tools`, `tool_choice`, `response_format`, `stream`, `choices`, `finish_reason` and `usage`.

| Feature | Supported through compatibility |
|---|---|
| Chat completions (`/v1/chat/completions`), including streaming and tools | Yes |
| Embeddings (`/v1/embeddings`) | Yes |
| Assistants and threads | No |
| Audio | No |
| Image generation | No |

For an eu-west or ap-south project, use https://eu-west.api.caramel.example/v1 or https://ap-south.api.caramel.example/v1. The project's key does not work against another region and returns 403 `region_mismatch`.

### OpenAI Python SDK

```python
import os
from openai import OpenAI

client = OpenAI(
    base_url="https://api.caramel.example/v1",
    api_key=os.environ["CARAMEL_API_KEY"],
)

resp = client.chat.completions.create(
    model="caramel-core-70b",
    messages=[{"role": "user", "content": "Hello from the OpenAI SDK"}],
)
print(resp.choices[0].message.content)
```

### OpenAI JavaScript SDK

```javascript
import OpenAI from "openai";

const client = new OpenAI({
  baseURL: "https://api.caramel.example/v1",
  apiKey: process.env.CARAMEL_API_KEY,
});

const resp = await client.chat.completions.create({
  model: "caramel-swift-8b",
  messages: [{ role: "user", content: "Hello" }],
});
```

### Spring AI

Use `spring-ai-starter-model-openai` with these properties:

```properties
spring.ai.openai.base-url=https://api.caramel.example
spring.ai.openai.api-key=${CARAMEL_API_KEY}
spring.ai.openai.chat.options.model=caramel-core-70b
```

The Spring AI base URL has no `/v1`, because the starter adds the API path itself.

### Migration checklist

1. **Base URL and key.** Point the client at https://api.caramel.example/v1 (or your region) and use a `crml_live_` key from Console → Project → Settings → API keys. Store it in `CARAMEL_API_KEY`, never in frontend code.
2. **Model names.** Replace model ids with Caramel models: caramel-swift-8b (fast, 32,768-token context), caramel-core-70b (general default, 131,072-token context), caramel-reason-120b (reasoning, 200,000-token context), caramel-coder-34b (code), caramel-embed-v2 (embeddings). The alias `caramel-core-latest` points to caramel-core-70b.
3. **max_tokens.** The Caramel default is 1024 and cannot exceed the model's max output: 4,096 for swift, 8,192 for core and coder, 16,384 for reason. A value that is too large returns 422 `max_tokens_too_large`.
4. **Parameter ranges.** `temperature` is 0 to 2 (default 0.7), `top_p` is 0 to 1 (default 1.0), `stop` allows up to 4 sequences and `tools` allows up to 128 tools.
5. **Reasoning.** Use `reasoning_effort` (`low`, `medium`, `high`) only with caramel-reason-120b. Streams carry `delta.reasoning_content` before `delta.content`.
6. **Errors.** Map Caramel error codes in your handler, such as 429 `rate_limit_exceeded`, 429 `concurrency_limit_exceeded`, 402 `spend_limit_reached` and 503 `model_overloaded`. Spend problems are 402, not 429.
7. **Rate limits.** Limits are per project and per model. Check the `X-RateLimit-*` headers and honor `Retry-After`.
8. **Embeddings.** If you switch embedding models, re-embed your whole corpus. caramel-embed-v2 vectors (1024, 512 or 256 dimensions) cannot be compared with vectors from another model.
9. **Unsupported features.** Replace assistants or threads with your own conversation storage and chat completions. Audio and image generation are not available.

### Common questions

- "I get 401 `invalid_api_key` after switching." You are probably still sending the old provider's key, or the key was copied with extra whitespace.
- "I get 404 `model_not_found`." The request still uses another provider's model name.
- "Do I have to use the Caramel SDKs?" No. The native SDKs (Python `caramel-ai`, JavaScript `@caramel-ai/sdk`, Java `ai.caramel:caramel-java`, all version 2.3.0) add conveniences such as automatic `Retry-After` handling, but OpenAI-compatible clients work for chat and embeddings.

Related sections: 15 Chat completions request reference; 25 Python SDK; 26 JavaScript and TypeScript SDK; 27 Java SDK and Spring AI integration.

## 25. Python SDK

This section explains how to install, configure and use the Caramel AI Python SDK (`caramel-ai`, current version 2.3.0) to call the Caramel Inference API for chat, streaming and error handling.

### Installation

```bash
pip install caramel-ai
```

The current version is 2.3.0, released on 2026-11-03. Version 2.3.0 added automatic `Retry-After` handling. To check your installed version, run `pip show caramel-ai`.

### Configuring the client

The client reads your API key from the `CARAMEL_API_KEY` environment variable:

```bash
export CARAMEL_API_KEY="crml_live_..."
```

```python
import caramel

client = caramel.Client()  # reads CARAMEL_API_KEY
```

Keep keys out of source code and notebooks that you share. Use `crml_test_` keys for development. Test keys are free, only work with caramel-swift-8b and are limited to 10 requests per minute. Their responses are real but marked `"test": true`.

### Defaults: retries and timeout

| Setting | Default | Notes |
|---|---|---|
| Retries | 2 | Configurable with `max_retries` |
| Timeout | 120 seconds | Matches the recommended read timeout for non-streaming requests |
| `Retry-After` | Honored automatically | Added in 2.3.0 |

```python
client = caramel.Client(max_retries=6, timeout=300)
```

The recommended retry policy for the API is exponential backoff with full jitter, base 1 second, factor 2, cap 32 seconds and at most 6 retries. Raise the timeout to 300 seconds when you send non-streaming requests to caramel-reason-120b with `reasoning_effort="high"`. Errors such as 400, 401, 403, 404 and 422 should never be retried, because retrying does not fix them.

### Chat completion

```python
resp = client.chat.completions.create(
    model="caramel-core-70b",
    messages=[
        {"role": "system", "content": "You are a helpful support assistant."},
        {"role": "user", "content": "What does finish_reason length mean?"},
    ],
    max_tokens=300,
    temperature=0.3,
)

print(resp.choices[0].message.content)
print(resp.choices[0].finish_reason)   # stop, length, tool_calls or content_filter
print(resp.usage.total_tokens)
```

Request fields match the REST API: `model`, `messages`, `max_tokens` (default 1024), `temperature` (0 to 2, default 0.7), `top_p` (0 to 1, default 1.0), `stop` (up to 4), `seed`, `response_format`, `tools` (up to 128), `tool_choice`, `reasoning_effort` (caramel-reason-120b only) and `user`.

### Streaming

```python
stream = client.chat.completions.create(
    model="caramel-swift-8b",
    messages=[{"role": "user", "content": "Write a haiku about latency."}],
    stream=True,
    stream_options={"include_usage": True},
)

for chunk in stream:
    if chunk.choices and chunk.choices[0].delta.content:
        print(chunk.choices[0].delta.content, end="", flush=True)
    if chunk.usage:
        print("\nTokens:", chunk.usage.total_tokens)
```

The SDK handles the server-sent events format for you, including `: keep-alive` comments and the final `data: [DONE]`. With caramel-reason-120b, read `chunk.choices[0].delta.reasoning_content` as well, which arrives before the answer content. The server closes a stream if no token is produced for 60 seconds.

### Reasoning example

```python
resp = client.chat.completions.create(
    model="caramel-reason-120b",
    reasoning_effort="low",
    max_tokens=4000,
    messages=[{"role": "user", "content": "Plan a zero-downtime API key rotation."}],
)
print(resp.usage.reasoning_tokens)  # billed as output tokens
```

### Handling errors

When a request fails, the SDK raises an exception that carries the HTTP status and the API error body (`type`, `code`, `message`, `param`, `request_id`). Typical handling:

- 429 `rate_limit_exceeded` or `concurrency_limit_exceeded`: the SDK retries automatically and honors `Retry-After`. If retries run out, slow down or lower `max_tokens`.
- 429 `daily_limit_exceeded`: the Free tier allows 200 requests per day and resets at 00:00 UTC. Retrying sooner does not help.
- 402 `spend_limit_reached`, `payment_failed` or `trial_expired`: fix billing in Console. Retrying will not help.
- 401 `invalid_api_key` or `api_key_expired`: check `CARAMEL_API_KEY`.

Log the `request_id` (the `X-Request-Id` header) with every failure, and include it in support tickets.

### Regions

The default base URL is https://api.caramel.example/v1 (us-east). Projects in eu-west or ap-south must send requests to https://eu-west.api.caramel.example/v1 or https://ap-south.api.caramel.example/v1. Otherwise requests return 403 `region_mismatch`.

### Common questions

- "The SDK says no API key was found." `CARAMEL_API_KEY` is not set in the environment that runs Python, for example a cron job, container or IDE run configuration.
- "Can I use the OpenAI Python SDK instead?" Yes. Set `base_url="https://api.caramel.example/v1"` and use your Caramel key. The native SDK adds automatic `Retry-After` handling.

Related sections: 2 Quickstart; 26 JavaScript and TypeScript SDK; 30 Handling 429 errors and retries; 32 Timeouts.

## 26. JavaScript and TypeScript SDK

This section explains how to install and use the Caramel AI JavaScript and TypeScript SDK (`@caramel-ai/sdk`, version 2.3.0) on Node.js 18 or later to call chat completions, stream responses and handle errors.

### Installation and requirements

```bash
npm install @caramel-ai/sdk
```

| Item | Value |
|---|---|
| Package | `@caramel-ai/sdk` |
| Current version | 2.3.0 (released 2026-11-03, with automatic `Retry-After` handling) |
| Runtime | Node.js 18+ |
| API key | `CARAMEL_API_KEY` environment variable |

### Creating a client

```typescript
import Caramel from "@caramel-ai/sdk";

const client = new Caramel(); // reads process.env.CARAMEL_API_KEY
```

Set the key in your server environment, for example `export CARAMEL_API_KEY="crml_live_..."`, or in your hosting provider's secret settings.

### Never call the API from the browser

Do not put a Caramel API key in a React, Vue or other browser bundle. Anyone can read a key that is shipped to the browser. Run the SDK on your server, for example in an Express route, a Next.js route handler or a serverless function, and have your frontend call your own endpoint. Leaked keys found on public GitHub are revoked automatically, and the organization owner is emailed. Revocation takes effect within 60 seconds globally.

### Chat completion

```typescript
const resp = await client.chat.completions.create({
  model: "caramel-core-70b",
  messages: [
    { role: "system", content: "You are a concise support assistant." },
    { role: "user", content: "How do I lower my time to first token?" },
  ],
  max_tokens: 300,
  temperature: 0.3,
});

console.log(resp.choices[0].message.content);
console.log(resp.choices[0].finish_reason); // stop | length | tool_calls | content_filter
console.log(resp.usage.total_tokens);
```

Field names match the REST API exactly (`max_tokens`, `response_format`, `tool_choice`, `reasoning_effort`), so JSON examples from the API reference can be pasted into the SDK call.

### Streaming

```typescript
const stream = await client.chat.completions.create({
  model: "caramel-swift-8b",
  messages: [{ role: "user", content: "Explain SSE in two sentences." }],
  stream: true,
  stream_options: { include_usage: true },
});

for await (const chunk of stream) {
  const delta = chunk.choices[0]?.delta;
  if (delta?.reasoning_content) process.stderr.write(delta.reasoning_content);
  if (delta?.content) process.stdout.write(delta.content);
  if (chunk.usage) console.log("\ntokens:", chunk.usage.total_tokens);
}
```

The SDK parses the server-sent events for you. It skips `: keep-alive` comments (sent every 15 seconds) and ends the loop at `data: [DONE]`. `reasoning_content` only appears with caramel-reason-120b.

### Relaying a stream to a browser

A common pattern is a Node.js endpoint that reads the Caramel stream and forwards text to the browser as its own SSE stream:

```typescript
app.post("/api/chat", async (req, res) => {
  res.setHeader("Content-Type", "text/event-stream");
  const stream = await client.chat.completions.create({
    model: "caramel-core-70b",
    messages: req.body.messages,
    stream: true,
  });
  for await (const chunk of stream) {
    const text = chunk.choices[0]?.delta?.content;
    if (text) res.write(`data: ${JSON.stringify({ text })}\n\n`);
  }
  res.write("data: [DONE]\n\n");
  res.end();
});
```

If the browser disconnects, stop reading the upstream stream. Streams cancelled by the client are billed for tokens generated up to the cancellation.

### Error handling

Errors carry the HTTP status and the API error body (`type`, `code`, `message`, `param`, `request_id`):

```typescript
try {
  await client.chat.completions.create({ model: "caramel-core-70b", messages });
} catch (err) {
  console.error(err.status, err.error?.code, err.error?.request_id);
}
```

- Retry 429, 500, 502, 503 and 504 with exponential backoff (base 1 second, factor 2, cap 32 seconds, at most 6 retries) and full jitter. Always honor `Retry-After`. Version 2.3.0 does this automatically.
- Do not retry 400, 401, 403, 404 or 422.
- In the raw stream, errors that happen after streaming has started arrive as a `data: {"error": {...}}` event followed by `data: [DONE]`. Mark the partial answer as incomplete.

### Timeouts

Recommended client timeouts: connect 10 seconds; read 120 seconds for non-streaming requests (300 seconds for caramel-reason-120b with `reasoning_effort: "high"`); for streaming, a first-token timeout of 30 seconds and an idle timeout of 60 seconds.

### Common questions

- "SyntaxError: Cannot use import statement." Your project uses CommonJS. Set `"type": "module"` in `package.json`, or use a TypeScript build that outputs ES modules.
- "I get 429 `rate_limit_exceeded` even though my replies are short." Tokens-per-minute limits count prompt tokens plus `max_tokens` when a request is admitted, and the count is corrected after completion. Lower `max_tokens` to what you need.
- "The SDK fails to install or run." Check that you are on Node.js 18 or later.

Related sections: 17 Streaming responses; 24 OpenAI compatibility and migration; 25 Python SDK; 30 Handling 429 errors and retries.

## 27. Java SDK and Spring AI integration

This section explains how Java applications call the Caramel Inference API, either with the native Caramel Java SDK (`ai.caramel:caramel-java:2.3.0`, Java 17+) or with Spring AI's OpenAI starter pointed at the Caramel base URL.

### Option 1: the Caramel Java SDK

| Item | Value |
|---|---|
| Maven coordinates | `ai.caramel:caramel-java:2.3.0` |
| Java version | 17 or later |
| API key | `CARAMEL_API_KEY` environment variable |
| Version 2.3.0 | Released 2026-11-03, with automatic `Retry-After` handling |

```xml
<dependency>
  <groupId>ai.caramel</groupId>
  <artifactId>caramel-java</artifactId>
  <version>2.3.0</version>
</dependency>
```

Create the client from the environment:

```java
CaramelClient client = CaramelClient.fromEnv();
```

`CaramelClient.fromEnv()` reads `CARAMEL_API_KEY`. The SDK uses the same request fields as the REST API (`model`, `messages`, `max_tokens`, `temperature`, `stream`, `tools`, `response_format`, `reasoning_effort`). See https://docs.caramel.example for the full Java method reference.

Create the client once and reuse it. Reusing one client keeps HTTP connections alive, which is one of the recommended latency optimizations.

### Option 2: Spring AI with the OpenAI starter

The Caramel chat completions and embeddings endpoints are OpenAI-compatible, so Spring AI's OpenAI starter works by changing the base URL, key and model.

Add the starter (manage the version with the Spring AI BOM):

```xml
<dependency>
  <groupId>org.springframework.ai</groupId>
  <artifactId>spring-ai-starter-model-openai</artifactId>
</dependency>
```

Configure `application.properties`:

```properties
spring.ai.openai.base-url=https://api.caramel.example
spring.ai.openai.api-key=${CARAMEL_API_KEY}
spring.ai.openai.chat.options.model=caramel-core-70b
```

Note that `spring.ai.openai.base-url` has no `/v1`. The starter appends the API path itself. "I get 404 errors from Spring AI." Check that you did not add `/v1` to the base URL. For an eu-west project, use `https://eu-west.api.caramel.example`. For ap-south, use `https://ap-south.api.caramel.example`. Using the wrong region returns 403 `region_mismatch`.

### Calling the model with ChatClient

```java
@RestController
class SupportController {

    private final ChatClient chatClient;

    SupportController(ChatClient.Builder builder) {
        this.chatClient = builder
            .defaultSystem("You are a concise technical support assistant.")
            .build();
    }

    @GetMapping("/ask")
    String ask(@RequestParam String q) {
        return chatClient.prompt().user(q).call().content();
    }

    @GetMapping(value = "/ask/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    Flux<String> askStream(@RequestParam String q) {
        return chatClient.prompt().user(q).stream().content();
    }
}
```

`stream()` uses the Caramel streaming endpoint (`stream: true`). Spring AI parses the `data:` chunks, the `: keep-alive` comments and the final `data: [DONE]` for you.

### Other models and options

- Switch models with `spring.ai.openai.chat.options.model`, for example `caramel-swift-8b` for the lowest latency or `caramel-reason-120b` for reasoning.
- Set `spring.ai.openai.chat.options.temperature` (0 to 2, default 0.7) and `spring.ai.openai.chat.options.max-tokens` (default 1024, never above the model's max output).
- For embeddings, set `spring.ai.openai.embedding.options.model=caramel-embed-v2`.

### Timeouts, retries and errors

Configure timeouts on the underlying HTTP client. The recommended values are a 10-second connect timeout and a 120-second read timeout for non-streaming calls (300 seconds for caramel-reason-120b with high reasoning effort). For streaming, use a 30-second first-token timeout and a 60-second idle timeout. The server closes a stream after 60 seconds without a token, and non-streaming requests that run longer than 600 seconds return 504 `gateway_timeout`.

Map provider failures to friendly messages in your application:

| Caramel error | Suggested handling |
|---|---|
| 429 `rate_limit_exceeded`, `concurrency_limit_exceeded` | Retry with backoff; honor `Retry-After`; show "busy, please retry" |
| 503 `model_overloaded`, `service_unavailable` | Retry with backoff; offer a retry button |
| 504 `gateway_timeout` | Stream instead, or reduce `max_tokens` |
| 402 `spend_limit_reached` | Do not retry; alert the project owner |
| 401 `invalid_api_key`, `api_key_expired` | Do not retry; check configuration |

### Keeping the key safe

Load `CARAMEL_API_KEY` from the environment or a secrets manager. Never log it, never return it in API responses and never send it to a browser. Grant the key only the `inference` scope (the default) unless the service also needs usage data (`read_usage`) or key management (`full`).

Related sections: 17 Streaming responses; 24 OpenAI compatibility and migration; 25 Python SDK; 32 Timeouts.

## 28. Content safety and the moderation endpoint

This section explains how Caramel AI content safety works: the built-in content filter on chat completions, the `content_filter` finish reason, the free moderation endpoint `POST /v1/moderations`, and the Acceptable Use Policy.

### The built-in content filter

All chat requests pass through a content filter. You do not need to turn it on. When the filter blocks output, the response ends with `finish_reason: "content_filter"`:

```json
{
  "id": "chatcmpl-c9",
  "object": "chat.completion",
  "created": 1795824000,
  "model": "caramel-core-70b",
  "choices": [
    {
      "message": {"role": "assistant", "content": ""},
      "finish_reason": "content_filter"
    }
  ],
  "usage": {"prompt_tokens": 58, "completion_tokens": 0, "reasoning_tokens": 0, "cached_tokens": 0, "total_tokens": 58}
}
```

In a stream, the chunk with `finish_reason: "content_filter"` arrives before `data: [DONE]`. Any text received before that chunk may be incomplete.

### Handling content_filter in your app

- Check `finish_reason` on every response. Do not present filtered output as a complete answer.
- Show a neutral message such as "I can't help with that request."
- Log the `X-Request-Id` so you can review the case or include it in a support ticket.
- Do not retry the same input in a loop. The result will usually be the same.

"Why did my harmless prompt get `content_filter`?" Review the full conversation, including the system prompt and earlier turns. Earlier content is part of the input. If you believe the result is wrong, contact support with the `X-Request-Id`, timestamp (UTC), model and project id. Never include your API key.

### The moderation endpoint

`POST /v1/moderations` is free. Use it to check user input before you send it to a chat model, or to check generated output before you show or publish it. It returns flags and scores from 0 to 1 for six categories:

| Category | Covers |
|---|---|
| `hate` | Hateful content targeting protected groups |
| `harassment` | Harassing or threatening content aimed at people |
| `self_harm` | Content about self-harm |
| `sexual` | Sexual content |
| `violence` | Violent content |
| `illicit` | Content that facilitates illegal activity |

### Example moderation request

```bash
curl https://api.caramel.example/v1/moderations \
  -H "Authorization: Bearer $CARAMEL_API_KEY" \
  -H "Content-Type: application/json" \
  -d '{"input": "Text submitted by a user in your app"}'
```

### Example moderation response

```json
{
  "results": [
    {
      "flagged": false,
      "categories": {
        "hate": false, "harassment": false, "self_harm": false,
        "sexual": false, "violence": false, "illicit": false
      },
      "category_scores": {
        "hate": 0.01, "harassment": 0.02, "self_harm": 0.00,
        "sexual": 0.00, "violence": 0.03, "illicit": 0.01
      }
    }
  ]
}
```

Scores range from 0 to 1, and a higher score means the content is more likely to belong to that category. Use the boolean flags for a simple decision, or set your own thresholds on the scores. A children's education app, for example, may block at lower scores than an internal research tool.

### A typical safety pipeline

1. Moderate user input with `POST /v1/moderations`. Block or ask the user to rephrase if it is flagged.
2. Send the request to chat completions with the `user` field set to your own end-user id. This helps abuse monitoring tell your users apart.
3. Check `finish_reason` for `content_filter`.
4. Optionally moderate the output before you publish it, for example on public forums or in generated marketing text.

### The user field and abuse monitoring

The optional `user` request field takes your own end-user identifier. Use a stable, opaque id, not an email address. API inputs and outputs are not used to train models. By default they are retained for 30 days for abuse monitoring and then deleted. Zero Data Retention (ZDR), where nothing is stored after the response, is available on the Enterprise tier.

### Acceptable Use Policy

All use of the Caramel Inference API must follow the Acceptable Use Policy at https://caramel.example/aup. The content filter and moderation endpoint help you comply, but you remain responsible for how your application uses model output. Report security vulnerabilities to security@caramel.example.

Related sections: 16 Chat completions response reference and finish reasons; 31 Error codes reference; 39 Data privacy, retention, security and compliance; 40 Support plans and contacting support.

## 29. Rate limits and usage tiers

This section explains how Caramel AI rate limits work on the Caramel Inference API, which usage tier your project is on, and how tiers change over time.

### How rate limits are scoped

Caramel AI applies rate limits per project and per model. Two projects in the same organization each get their own limits, and within one project, traffic to caramel-swift-8b does not consume the limit for caramel-core-70b. Billing is per organization, but rate limits, usage and spend limits are per project.

Three kinds of limits apply:

- **Requests per minute (RPM):** how many requests the project can send to one model in a minute.
- **Tokens per minute (TPM):** how many tokens the project can use with one model in a minute.
- **Concurrent streams:** how many streaming responses (`stream: true`) can be open at the same time.

The Free tier also has a daily cap of 200 requests per day, which resets at 00:00 UTC.

### Usage tiers

| Tier | How you get it | RPM | TPM | Concurrent streams | Other |
|---|---|---|---|---|---|
| Free | Sign up | 20 | 40,000 | 2 | 200 requests per day; $5 trial credit valid 30 days |
| Developer | Add a payment method | 500 | 500,000 | 20 | None |
| Scale | Automatic after $500 cumulative paid spend AND 14 days since first payment | 3,000 | 4,000,000 | 100 | EU data residency available |
| Enterprise | Contract with sales (sales@caramel.example) | Custom | Custom | Custom | Zero Data Retention (ZDR), 24/7 support |

### Limits for caramel-reason-120b

The reasoning model caramel-reason-120b has limits that are one fifth (1/5) of the table values. Applied to RPM and TPM, that gives:

| Tier | caramel-reason-120b RPM | caramel-reason-120b TPM |
|---|---|---|
| Free | 4 | 8,000 |
| Developer | 100 | 100,000 |
| Scale | 600 | 800,000 |
| Enterprise | Custom | Custom |

### How TPM is counted

TPM is counted at admission time as the prompt tokens plus the `max_tokens` value you request. After the completion finishes, the count is corrected to the tokens actually used. This means a request with a short prompt but `max_tokens: 8192` reserves far more of your TPM budget than it will likely use. Setting `max_tokens` close to the output you actually need lets more requests through in the same minute. The default `max_tokens` is 1024.

### Rate-limit response headers

Every response includes headers that show where you stand:

| Header | Meaning |
|---|---|
| `X-RateLimit-Limit-Requests` | Your RPM limit for this model |
| `X-RateLimit-Remaining-Requests` | Requests left in the current window |
| `X-RateLimit-Limit-Tokens` | Your TPM limit for this model |
| `X-RateLimit-Remaining-Tokens` | Tokens left in the current window |
| `X-RateLimit-Reset-Requests` | Seconds until the request limit resets |
| `X-RateLimit-Reset-Tokens` | Seconds until the token limit resets |
| `Retry-After` | Seconds to wait, sent on HTTP 429 responses |

Read these headers to throttle your client before you hit a 429, instead of waiting for errors.

### Tier upgrades and downgrades

- Tier upgrades are automatic and checked hourly. You do not need to file a request.
- Free to Developer happens when you add a payment method in the Console.
- Developer to Scale happens when both conditions are true: $500 cumulative paid spend and at least 14 days since your first payment.
- Enterprise requires a contract with sales@caramel.example and has custom limits.
- There is no downgrade except on payment failure. After a payment failure there is a 7-day grace period, then the organization drops to Free tier limits.

### Test keys

Test keys (prefix `crml_test_`) are free, work only with caramel-swift-8b, and are limited to 10 requests per minute regardless of tier. Their responses are real but marked `"test": true`.

### Batch traffic

Requests submitted through the Batch API (POST /v1/batches) do not count against RPM or TPM. Offline or bulk work is a good fit for batch, which is also 50% cheaper on input and output.

### What happens when you exceed a limit

Exceeding RPM or TPM returns HTTP 429 with error type `rate_limit_error` and code `rate_limit_exceeded`. Too many open streams returns `concurrency_limit_exceeded`. Passing the Free tier's 200 requests per day returns `daily_limit_exceeded`. Spend problems are not 429 errors; they return HTTP 402 (for example `spend_limit_reached`).

Related sections: 30 Handling 429 errors and retries; 22 Batch API; 35 How billing works; 38 Usage monitoring.

## 30. Handling 429 errors and retries

This section explains how to handle HTTP 429 errors from the Caramel Inference API and how to retry failed requests safely with exponential backoff and the `Retry-After` header.

### The three kinds of 429

All three return HTTP 429 with `error.type` set to `rate_limit_error`. The `error.code` tells you which limit you hit:

| Code | Cause | What to do |
|---|---|---|
| `rate_limit_exceeded` | Requests per minute (RPM) or tokens per minute (TPM) exceeded for this project and model | Wait the number of seconds in `Retry-After`, then retry |
| `concurrency_limit_exceeded` | Too many simultaneous streams (Free 2, Developer 20, Scale 100) | Wait for an open stream to finish, or queue streams on the client |
| `daily_limit_exceeded` | Free tier cap of 200 requests per day reached | Wait for the reset at 00:00 UTC, or add a payment method to move to Developer |

Spend problems are not 429. If you see HTTP 402 `spend_limit_reached`, `payment_failed` or `trial_expired`, retrying will not help; fix the billing issue instead.

A typical 429 body:

```json
{
  "error": {
    "type": "rate_limit_error",
    "code": "rate_limit_exceeded",
    "message": "Rate limit exceeded for caramel-core-70b.",
    "param": null,
    "request_id": "<same value as the X-Request-Id header>"
  }
}
```

### Recommended retry policy

Caramel AI recommends this policy for all clients:

- Exponential backoff with full jitter.
- Base delay 1 second, factor 2, cap 32 seconds.
- Maximum 6 retries.
- Always honor `Retry-After` when it is present. It is sent in seconds on every 429.
- Never retry 400, 401, 403, 404 or 422. These will fail again with the same input.
- Retry 408, 429, 500, 502, 503 and 504.

With full jitter, the delay before retry number `n` (starting at 0) is a random value between 0 and `min(32, 1 * 2^n)` seconds. The upper bounds for the six retries are 1, 2, 4, 8, 16 and 32 seconds.

Add an `Idempotency-Key` header to POST requests you might retry. Idempotency keys are stored for 24 hours. Reusing the same key with a different body returns 409 `idempotency_conflict`, so generate one key per logical request and reuse it only for retries of that exact request.

### Python example

```python
import os
import random
import time
import uuid

import requests

API_URL = "https://api.caramel.example/v1/chat/completions"
RETRYABLE = {408, 429, 500, 502, 503, 504}
BASE, FACTOR, CAP, MAX_RETRIES = 1.0, 2.0, 32.0, 6


def backoff_delay(attempt: int) -> float:
    # Full jitter: random value between 0 and the capped exponential bound.
    return random.uniform(0, min(CAP, BASE * FACTOR ** attempt))


def chat_with_retry(payload: dict) -> dict:
    headers = {
        "Authorization": f"Bearer {os.environ['CARAMEL_API_KEY']}",
        "Idempotency-Key": str(uuid.uuid4()),  # same key for every retry
    }
    for attempt in range(MAX_RETRIES + 1):
        # connect timeout 10 s, read timeout 120 s
        resp = requests.post(API_URL, json=payload, headers=headers, timeout=(10, 120))
        if resp.status_code < 400:
            return resp.json()

        code = resp.json().get("error", {}).get("code")
        if (resp.status_code not in RETRYABLE
                or code == "daily_limit_exceeded"
                or attempt == MAX_RETRIES):
            print("Failed, X-Request-Id:", resp.headers.get("X-Request-Id"))
            resp.raise_for_status()

        retry_after = resp.headers.get("Retry-After")
        delay = float(retry_after) if retry_after else backoff_delay(attempt)
        time.sleep(delay)
```

### Java example

```java
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

public class CaramelRetry {
    private static final Set<Integer> RETRYABLE = Set.of(408, 429, 500, 502, 503, 504);
    private static final int MAX_RETRIES = 6;
    private static final double BASE = 1.0, FACTOR = 2.0, CAP = 32.0;

    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .build();

    public String chat(String jsonBody) throws Exception {
        String idempotencyKey = UUID.randomUUID().toString();
        for (int attempt = 0; attempt <= MAX_RETRIES; attempt++) {
            HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create("https://api.caramel.example/v1/chat/completions"))
                    .timeout(Duration.ofSeconds(120))
                    .header("Authorization", "Bearer " + System.getenv("CARAMEL_API_KEY"))
                    .header("Content-Type", "application/json")
                    .header("Idempotency-Key", idempotencyKey)
                    .POST(HttpRequest.BodyPublishers.ofString(jsonBody))
                    .build();
            HttpResponse<String> resp = http.send(req, HttpResponse.BodyHandlers.ofString());
            int status = resp.statusCode();
            if (status < 400) {
                return resp.body();
            }
            boolean daily = resp.body().contains("\"daily_limit_exceeded\"");
            if (!RETRYABLE.contains(status) || daily || attempt == MAX_RETRIES) {
                String requestId = resp.headers().firstValue("X-Request-Id").orElse("unknown");
                throw new IllegalStateException("HTTP " + status + ", X-Request-Id " + requestId);
            }
            double delaySeconds = resp.headers().firstValue("Retry-After")
                    .map(Double::parseDouble)
                    .orElseGet(() -> ThreadLocalRandom.current()
                            .nextDouble(0, Math.min(CAP, BASE * Math.pow(FACTOR, attempt))));
            Thread.sleep((long) (delaySeconds * 1000));
        }
        throw new IllegalStateException("unreachable");
    }
}
```

### SDK built-in retries

The official SDKs version 2.3.0 (Python, JavaScript/TypeScript and Java) handle `Retry-After` automatically. The Python SDK retries 2 times by default; change it with `max_retries`, for example `caramel.Client(max_retries=6)`. If you add your own retry loop on top of an SDK, lower the SDK retries to avoid retrying too many times.

### Avoiding 429 in the first place

- Read `X-RateLimit-Remaining-Requests` and `X-RateLimit-Remaining-Tokens` and slow down before they reach zero.
- Lower `max_tokens`. TPM counts prompt tokens plus `max_tokens` at admission time.
- Move bulk work to the Batch API, which does not count against RPM or TPM.
- Split traffic across projects only for genuinely separate workloads, since limits are per project and per model.
- Wait for the automatic upgrade to Scale (3,000 RPM, 4,000,000 TPM) after $500 cumulative paid spend and 14 days since first payment.

Related sections: 29 Rate limits and usage tiers; 31 Error codes reference; 32 Timeouts; 25 Python SDK.

## 31. Error codes reference

This section lists every error type and code returned by the Caramel Inference API, what each one means, and whether a client should retry it.

### Error body format

Every error response uses the same JSON shape:

```json
{
  "error": {
    "type": "invalid_request_error",
    "code": "invalid_parameter",
    "message": "temperature must be between 0 and 2.",
    "param": "temperature",
    "request_id": "<same value as the X-Request-Id header>"
  }
}
```

- `type` is the error family and maps to the HTTP status.
- `code` is the specific reason. Branch your code on `code`, not on `message`.
- `param` names the request field at fault, when there is one.
- `request_id` matches the `X-Request-Id` response header. Include it in support tickets.

Requests that fail with a 4xx or 5xx status are not billed.

### Full reference table

| HTTP | type | Common codes | Retry? |
|---|---|---|---|
| 400 | `invalid_request_error` | `invalid_parameter`, `missing_parameter`, `invalid_json` | No |
| 401 | `authentication_error` | `invalid_api_key`, `api_key_expired`, `missing_api_key` | No |
| 402 | `billing_error` | `spend_limit_reached`, `payment_failed`, `trial_expired` | No (fix billing) |
| 403 | `permission_error` | `insufficient_scope`, `region_mismatch`, `model_not_enabled` | No |
| 404 | `not_found_error` | `model_not_found`, `model_retired`, `batch_not_found` | No |
| 408 | `timeout_error` | `request_timeout` (client sent the request too slowly) | Yes |
| 409 | `conflict_error` | `idempotency_conflict` | No |
| 413 | `invalid_request_error` | `payload_too_large` | No |
| 422 | `invalid_request_error` | `context_length_exceeded`, `max_tokens_too_large` | No (shorten) |
| 429 | `rate_limit_error` | `rate_limit_exceeded`, `concurrency_limit_exceeded`, `daily_limit_exceeded` | Yes, with backoff |
| 500 | `api_error` | `internal_error` | Yes |
| 502 | `api_error` | `bad_gateway` | Yes |
| 503 | `overloaded_error` | `model_overloaded`, `service_unavailable` | Yes, with backoff |
| 504 | `timeout_error` | `gateway_timeout` (generation exceeded 600 s) | Yes, or stream / reduce `max_tokens` |

### Client errors (4xx)

- **400 `invalid_parameter`, `missing_parameter`, `invalid_json`:** the request is malformed. Check `param`. Common causes: `temperature` outside 0 to 2, `top_p` outside 0 to 1, more than 4 `stop` sequences, more than 128 `tools`, or a missing `model` or `messages` field.
- **401 `invalid_api_key`, `missing_api_key`, `api_key_expired`:** send `Authorization: Bearer <key>`. Keys can have an optional expiry of 30, 90, 180 or 365 days; an expired key returns `api_key_expired`. Revoked keys stop working within 60 seconds globally.
- **402 `spend_limit_reached`:** the project hit 100% of its monthly spend limit. Raise the limit or wait for the month to reset at 00:00 UTC on the 1st.
- **402 `payment_failed`:** the card charge failed. Update the payment method. After a 7-day grace period the organization drops to Free tier limits.
- **402 `trial_expired`:** the $5 Free trial credit expired 30 days after sign-up. Add a payment method.
- **403 `insufficient_scope`:** the key's scope does not allow this endpoint. `inference` covers chat, completions, embeddings and batches; `read_usage` covers GET /v1/usage only; `full` covers everything including key management.
- **403 `region_mismatch`:** the key's project lives in a different home region than the base URL you called. Use the project's regional URL: https://api.caramel.example/v1 (us-east), https://eu-west.api.caramel.example/v1 (eu-west) or https://ap-south.api.caramel.example/v1 (ap-south).
- **403 `model_not_enabled`:** the requested model is not enabled for this request. Contact support with the `X-Request-Id`.
- **404 `model_not_found`:** check the model id against GET /v1/models.
- **404 `model_retired`:** the model has passed its retirement date. `caramel-core-v1` retires on 2026-12-31; migrate to caramel-core-70b.
- **404 `batch_not_found`:** the batch id is wrong or belongs to another project. Batch results are kept 30 days.
- **408 `request_timeout`:** your client sent the request body too slowly. Retry, and check upload speed and proxies.
- **409 `idempotency_conflict`:** an `Idempotency-Key` (stored 24 hours) was reused with a different body. Use a new key for a new request.
- **413 `payload_too_large`:** the request body exceeds 10 MB.
- **422 `context_length_exceeded`:** the input does not fit the model's context window (for example 32,768 tokens for caramel-swift-8b, 131,072 for caramel-core-70b, 200,000 for caramel-reason-120b). Shorten the prompt or choose a model with a larger window.
- **422 `max_tokens_too_large`:** `max_tokens` exceeds the model's max output (4,096 for caramel-swift-8b, 8,192 for caramel-core-70b, 16,384 for caramel-reason-120b including reasoning tokens).
- **429:** see the retry rules. Honor `Retry-After`.

### Server errors (5xx)

- **500 `internal_error` and 502 `bad_gateway`:** transient. Retry with exponential backoff with full jitter (base 1 s, factor 2, cap 32 s, max 6 retries).
- **503 `model_overloaded`, `service_unavailable`:** capacity is temporarily short. Retry with backoff and check https://status.caramel.example.
- **504 `gateway_timeout`:** a non-streaming generation ran longer than 600 seconds. Use `stream: true`, lower `max_tokens`, or lower `reasoning_effort` on caramel-reason-120b.

### Errors during streaming

If an error happens after a stream has started, the HTTP status is already 200. The error arrives as an event `data: {"error": {...}}` followed by `data: [DONE]`. Parse each `data:` line for an `error` object, not only the HTTP status. A stream that produces no token for 60 seconds is closed by the server (`stream_idle_timeout`).

Related sections: 30 Handling 429 errors and retries; 5 Authentication errors and API key security; 32 Timeouts; 41 Troubleshooting FAQ.

## 32. Timeouts

This section explains the server-side time limits of the Caramel Inference API and the client timeout settings Caramel AI recommends for streaming and non-streaming requests.

### Server-side limits

| Limit | Value | Result when exceeded |
|---|---|---|
| Maximum duration of a non-streaming request | 600 seconds | HTTP 504, type `timeout_error`, code `gateway_timeout` |
| Stream idle timeout | 60 seconds without a token | Server closes the stream (`stream_idle_timeout`) |
| Client upload too slow | Request body not received in time | HTTP 408, type `timeout_error`, code `request_timeout` |

During a stream the server sends a heartbeat comment line `: keep-alive` every 15 seconds. The heartbeat keeps proxies and load balancers from closing an idle connection, but it does not count as a token. Your SSE parser should ignore lines that start with `:`.

### Recommended client settings

| Setting | Recommended value |
|---|---|
| Connect timeout | 10 seconds |
| Read timeout, non-streaming | 120 seconds |
| Read timeout, non-streaming, caramel-reason-120b with `reasoning_effort: "high"` | 300 seconds |
| Streaming: first-token timeout | 30 seconds |
| Streaming: idle timeout between tokens | 60 seconds |

The Python SDK uses a default timeout of 120 seconds and 2 built-in retries (configurable with `max_retries`). If you call caramel-reason-120b at high effort without streaming, raise the timeout to 300 seconds.

### Why reasoning requests take longer

caramel-reason-120b produces reasoning tokens before its answer. Its typical time to first token is about 1.2 seconds at low effort and several seconds at high effort, and its typical output speed is about 60 tokens per second. Its max output is 16,384 tokens including reasoning tokens. At 60 tokens per second, generating 16,384 tokens takes roughly 273 seconds, which is why the 120-second default read timeout is too short for high effort. With streaming, the reasoning model sends `choices[0].delta.reasoning_content` before `content`, so the first-token timeout is satisfied as soon as reasoning begins.

### Choosing between streaming and non-streaming

- **Streaming (`stream: true`)** is the best way to avoid timeouts on long outputs. The connection stays active while tokens arrive, and the user sees progress. Use a 30-second first-token timeout and a 60-second idle timeout.
- **Non-streaming** waits for the whole response. Long generations can approach the 600-second server limit and return 504 `gateway_timeout`.
- **Batch API** suits work that does not need an immediate answer. Results arrive within 24 hours (most finish in under 2 hours) and cost 50% less.

### Example: Python with explicit timeouts

```python
import requests

resp = requests.post(
    "https://api.caramel.example/v1/chat/completions",
    headers={"Authorization": "Bearer " + api_key},
    json={"model": "caramel-core-70b", "messages": messages, "max_tokens": 1024},
    timeout=(10, 120),  # (connect, read) in seconds
)
```

### Example: Java HttpClient

```java
HttpClient http = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(10))
        .build();

HttpRequest req = HttpRequest.newBuilder()
        .uri(URI.create("https://api.caramel.example/v1/chat/completions"))
        .timeout(Duration.ofSeconds(300)) // caramel-reason-120b, reasoning_effort high
        .header("Authorization", "Bearer " + System.getenv("CARAMEL_API_KEY"))
        .header("Content-Type", "application/json")
        .POST(HttpRequest.BodyPublishers.ofString(body))
        .build();
```

### What to do after a timeout

- **504 `gateway_timeout`:** retry is allowed, but first make the request smaller or faster. Switch to streaming, lower `max_tokens`, lower `reasoning_effort`, or use a faster model such as caramel-swift-8b (about 180 tokens per second) or caramel-core-70b (about 90 tokens per second).
- **408 `request_timeout`:** retry. Check for slow uploads, large bodies (the limit is 10 MB) or a proxy that buffers requests.
- **Client-side timeout with no response:** retry with exponential backoff with full jitter (base 1 s, factor 2, cap 32 s, max 6 retries), and send an `Idempotency-Key` so a retry is not processed as a new request. Idempotency keys are stored 24 hours.
- **Stream closed by idle timeout:** the server produced no token for 60 seconds. Retry the request; if it repeats, check https://status.caramel.example.

### Billing note for cancelled streams

If your client cancels a stream because of its own timeout, you are billed for tokens generated up to cancellation. Requests that fail with 4xx or 5xx errors, including 504 `gateway_timeout`, are not billed.

Related sections: 17 Streaming responses; 31 Error codes reference; 33 Latency optimization; 18 Reasoning output.

## 33. Latency optimization

This section explains how to reduce latency on the Caramel Inference API, including time to first token (TTFT), output speed, and the settings that make Caramel AI responses arrive faster.

### Two kinds of latency

- **Time to first token (TTFT):** how long until the first token arrives. It matters most for chat interfaces.
- **Output speed:** how many tokens per second the model generates after the first token. It decides the total time for long answers.

Total time for a response is roughly TTFT plus output tokens divided by output speed.

### Typical numbers

Typical TTFT is measured at p50 in us-east with prompts under 2,000 tokens.

| Model | Typical TTFT (p50) | Typical output speed |
|---|---|---|
| caramel-swift-8b | about 150 ms | about 180 tokens/s |
| caramel-core-70b | about 350 ms | about 90 tokens/s |
| caramel-reason-120b | about 1.2 s at low effort, several seconds at high effort | about 60 tokens/s |

Worked example: a 1,000-token answer from caramel-core-70b takes about 0.35 s + 1,000 / 90 s, which is about 11.5 seconds in total. The same answer from caramel-swift-8b takes about 0.15 s + 1,000 / 180 s, which is about 5.7 seconds. With streaming, the user sees the first words after 350 ms or 150 ms instead of waiting for the full answer.

### Optimization checklist

1. **Stream responses.** Set `stream: true`. Streaming does not make generation faster, but users see text after the TTFT instead of after the whole answer. Add `stream_options: {"include_usage": true}` to get token usage in the final chunk.
2. **Choose the smallest model that works.** caramel-swift-8b is the fastest. caramel-core-70b is the best general default. Use caramel-reason-120b only when you need step-by-step reasoning.
3. **Lower `max_tokens`.** Shorter outputs finish sooner. Lower `max_tokens` also reduces TPM reservation, because TPM counts prompt tokens plus `max_tokens` at admission time.
4. **Use prompt caching.** Keep a stable prompt prefix of at least 1,024 tokens (system prompt, tool definitions, reference text) at the start of every request. Caching is automatic for identical prefixes, the cache lives 5 minutes and is refreshed on each hit, and `usage.cached_tokens` shows hits. It works on caramel-swift-8b, caramel-core-70b and caramel-reason-120b. Put variable content such as the user's message at the end.
5. **Reuse HTTP connections.** Use keep-alive and one long-lived client object instead of opening a new connection per request. Creating one SDK client (for example `caramel.Client()` in Python or `CaramelClient.fromEnv()` in Java) and reusing it avoids repeated TLS handshakes.
6. **Call the closest region.** Use https://api.caramel.example/v1 (us-east, Virginia), https://eu-west.api.caramel.example/v1 (eu-west, Frankfurt) or https://ap-south.api.caramel.example/v1 (ap-south, Mumbai). A project's home region is chosen at creation and cannot be changed; create a new project in a closer region if needed. Calling another region's URL returns 403 `region_mismatch`.
7. **Use the Batch API for offline work.** Batch jobs do not compete with interactive traffic for your RPM and TPM, cost 50% less, and return within 24 hours (most finish in under 2 hours).
8. **Reduce `reasoning_effort`.** On caramel-reason-120b, `reasoning_effort` accepts low, medium (default) and high. Lower effort means fewer reasoning tokens and a faster first answer token.

### Measuring latency

- Log the time from sending the request to the first `data:` chunk containing `choices[0].delta.content` (or `reasoning_content` for caramel-reason-120b). That is your TTFT.
- Log the total duration and `usage.completion_tokens` to compute output speed.
- Log the `X-Request-Id` header for slow requests so support can investigate them.
- Compare your numbers with the typical values in the table in this section. Those values are measured at p50 in us-east for prompts under 2,000 tokens, so requests with much longer prompts should not be expected to match them.

### When latency is high

- Check https://status.caramel.example for incidents. Updates are posted every 30 minutes during an incident.
- Watch for HTTP 503 `model_overloaded`, which signals temporary capacity shortage; retry with backoff.
- Check whether your client waits for retries. The SDKs 2.3.0 honor `Retry-After` automatically, so a 429 can look like a slow response.
- Check the region. Calling us-east from Asia adds network time; ap-south may be closer.

Related sections: 13 Choosing the right model; 17 Streaming responses; 23 Prompt caching; 32 Timeouts.

## 34. Reliability, SLA and the status page

This section explains the Caramel AI service level agreement (SLA) for the Caramel Inference API, the service credits it offers, and how to follow incidents on the status page.

### SLA by tier

| Tier | Monthly uptime commitment | Service credits |
|---|---|---|
| Free | No SLA | None |
| Developer | No SLA | None |
| Scale | 99.5% | 10% of the monthly fee if uptime is below 99.5% |
| Enterprise | 99.9% | 10% of the monthly fee if uptime is below 99.9%; 25% if below 99.0% |

Preview models are excluded from the SLA. caramel-vision-34b is in preview (since 2026-08-15) and is not covered, even on Scale or Enterprise.

### Claiming service credits

- Service credits must be claimed within 30 days through support.
- Scale customers contact support by email (support@caramel.example) or Console chat.
- Enterprise customers can use 24/7 phone, email or their shared Slack channel.
- Include the affected project id, the time window in UTC, the models involved, and example `X-Request-Id` values from failed requests.

### The status page

The status page is at https://status.caramel.example. It shows the current state of the API and posts incident reports.

- Subscribe by email, RSS or webhook to get notified.
- During an incident, updates are posted every 30 minutes.
- Check the status page first when you see a burst of 5xx errors, such as 500 `internal_error`, 502 `bad_gateway`, 503 `model_overloaded` or `service_unavailable`, or 504 `gateway_timeout`.

A webhook subscription is useful for operations teams: route it to your alerting tool so on-call engineers know about a provider incident before they start debugging their own code.

### Designing for reliability

Even with an SLA, build your client to survive short failures:

- **Retry transient errors.** Retry 408, 429, 500, 502, 503 and 504 with exponential backoff with full jitter: base 1 second, factor 2, cap 32 seconds, maximum 6 retries. Always honor `Retry-After` when present. Never retry 400, 401, 403, 404 or 422.
- **Use idempotency keys.** Send an `Idempotency-Key` header on POST requests. Keys are stored for 24 hours, so a retry after a network error is not processed twice. Reusing a key with a different body returns 409 `idempotency_conflict`.
- **Set timeouts.** Connect timeout 10 seconds, read timeout 120 seconds for non-streaming requests (300 seconds for caramel-reason-120b at high reasoning effort), first-token timeout 30 seconds and idle timeout 60 seconds for streams.
- **Handle mid-stream errors.** An error after a stream starts arrives as `data: {"error": {...}}` followed by `data: [DONE]`. Show a friendly message and offer a retry.
- **Fall back to another model.** If caramel-reason-120b returns 503 `model_overloaded`, a fallback to caramel-core-70b can keep your product working with a simpler answer.
- **Move non-urgent work to the Batch API.** Batch jobs complete within 24 hours (most in under 2 hours) and do not depend on real-time capacity.
- **Plan for model retirement.** Deprecated models keep working until their retirement date, with at least 90 days notice by email and changelog. `caramel-core-v1` was deprecated on 2026-07-01 and retires on 2026-12-31; after that it returns 404 `model_retired`.

### Failed requests are not billed

Requests that fail with a 4xx or 5xx status are not billed. Streams cancelled by the client are billed for tokens generated up to cancellation.

### Reporting an outage you see but the status page does not

If you see errors and the status page shows no incident, contact support for your tier. Include the `X-Request-Id`, the timestamp in UTC, the model and the project id. Never send your API key to support.

Related sections: 30 Handling 429 errors and retries; 31 Error codes reference; 40 Support plans and contacting support; 14 Model lifecycle.

## 35. How billing works

This section explains how Caramel AI bills for the Caramel Inference API: what is charged, when invoices are issued, and how the organization, projects and payment methods fit together.

### Billing basics

- **Unit:** you are billed per token. Input (prompt) tokens and output (completion) tokens have separate prices. Reasoning tokens from caramel-reason-120b are billed as output tokens.
- **Scope:** billing is per organization. One organization receives one invoice covering all its projects. Rate limits, usage and spend limits are tracked per project.
- **Timing:** billing is monthly in arrears. You use the API during the month, and the invoice for that usage is issued on the 1st of the following month.
- **Currency:** all invoices are in USD.
- **Payment:** the card on file is charged automatically when the invoice is issued. Enterprise customers can pay by invoice with net 30 terms.
- **Taxes:** VAT or GST is added based on the billing address.

### What is and is not billed

| Situation | Billed? |
|---|---|
| Successful request | Yes, for input and output tokens used |
| Reasoning tokens (caramel-reason-120b) | Yes, as output tokens |
| Cached input tokens (prompt caching) | Yes, at 25% of the input price |
| Batch API requests | Yes, with a 50% discount on input and output |
| Request that fails with 4xx or 5xx | No |
| Stream cancelled by the client | Yes, for tokens generated up to cancellation |
| Test key (`crml_test_`) requests | No, test keys are free |
| POST /v1/moderations | No, the moderations endpoint is free |

### Where tokens come from in a response

Every chat completion returns a `usage` object with `prompt_tokens`, `completion_tokens`, `reasoning_tokens`, `cached_tokens` and `total_tokens`. These are the counts that billing uses. For streaming requests, set `stream_options: {"include_usage": true}` to receive the usage object in the final chunk.

### Prices

Prices are in USD per 1 million tokens. The docs list prices for three models only:

| Model | Input | Output | Cached input |
|---|---|---|---|
| caramel-swift-8b | $0.10 | $0.30 | $0.025 |
| caramel-core-70b | $0.60 | $1.80 | $0.15 |
| caramel-reason-120b | $2.50 | $10.00 | $0.625 |

Prices for caramel-coder-34b, caramel-vision-34b and caramel-embed-v2 are published only on https://caramel.example/pricing.

### The billing lifecycle of a new organization

1. **Sign up (Free tier).** You get a $5 trial credit that is valid for 30 days. The Free tier allows 20 RPM, 40,000 TPM, 2 concurrent streams and 200 requests per day.
2. **Trial expiry.** 30 days after sign-up the trial credit expires. Requests then return HTTP 402 `trial_expired` until you add a payment method.
3. **Add a payment method (Developer tier).** Adding a payment method moves the organization to the Developer tier (500 RPM, 500,000 TPM, 20 concurrent streams). Usage is now billed monthly in arrears.
4. **Grow (Scale tier).** After $500 cumulative paid spend and 14 days since your first payment, the organization moves to Scale automatically (3,000 RPM, 4,000,000 TPM, 100 concurrent streams). Tier upgrades are checked hourly.
5. **Enterprise.** Custom limits, Zero Data Retention, 24/7 support and payment by invoice (net 30) come with a contract from sales@caramel.example.

### Prepaid credits

You can buy prepaid credits from $10 to $10,000 in the Console. Credits are used before the card is charged, and they expire 12 months after purchase.

### Spend limits

Each project can have a monthly spend limit. At 80% of the limit an email alert is sent. At 100%, requests in that project return HTTP 402 `spend_limit_reached` until the limit is raised or the month resets at 00:00 UTC on the 1st. Spend limits are not rate limits; they never return 429.

### Payment failure

If a charge fails, requests can return HTTP 402 `payment_failed`. There is a 7-day grace period to fix the payment method. After that, the organization drops to Free tier limits. Payment failure is the only case where a tier is downgraded.

### Disputes and refunds

To dispute a charge or request a refund, email billing@caramel.example within 30 days of the invoice date. Include the organization name, the invoice date and, for usage questions, example `X-Request-Id` values.

Related sections: 36 Pricing; 37 Invoices, payment methods, credits and spend limits; 38 Usage monitoring; 29 Rate limits and usage tiers.

## 36. Pricing

This section lists Caramel AI prices for the Caramel Inference API and shows worked cost examples for standard, cached and batch requests.

### Published prices

All prices are in USD per 1 million tokens.

| Model | Input | Output | Cached input |
|---|---|---|---|
| caramel-swift-8b | $0.10 | $0.30 | $0.025 |
| caramel-core-70b | $0.60 | $1.80 | $0.15 |
| caramel-reason-120b | $2.50 | $10.00 | $0.625 |

Prices for caramel-coder-34b, caramel-vision-34b and caramel-embed-v2 are published only on https://caramel.example/pricing. The documentation does not list numbers for these three models. Always check the pricing page for them.

### Pricing rules

- **Reasoning tokens** from caramel-reason-120b are billed as output tokens. They appear in `usage.reasoning_tokens`.
- **Prompt caching:** cached input tokens are billed at 25% of the input price, as shown in the cached input column. Caching is automatic for identical prompt prefixes of at least 1,024 tokens and works on caramel-swift-8b, caramel-core-70b and caramel-reason-120b. Hits appear in `usage.cached_tokens`.
- **Batch API:** 50% discount on input and output tokens.
- **Test keys** (`crml_test_`) are free.
- **Failed requests** (4xx or 5xx) are not billed.
- **Cancelled streams** are billed for tokens generated up to cancellation.
- **Taxes** (VAT or GST) are added based on billing address.

### Batch prices

Applying the 50% batch discount to the published prices:

| Model | Batch input | Batch output |
|---|---|---|
| caramel-swift-8b | $0.05 | $0.15 |
| caramel-core-70b | $0.30 | $0.90 |
| caramel-reason-120b | $1.25 | $5.00 |

### How to calculate cost

Cost = (input tokens / 1,000,000 x input price) + (output tokens / 1,000,000 x output price), with cached tokens priced at the cached input rate and reasoning tokens counted as output.

### Example 1: a simple job on caramel-core-70b

A job uses 2,000,000 input tokens and 500,000 output tokens on caramel-core-70b.

- Input: 2,000,000 / 1,000,000 x $0.60 = $1.20
- Output: 500,000 / 1,000,000 x $1.80 = $0.90
- Total: $1.20 + $0.90 = **$2.10**

### Example 2: a support chatbot on caramel-swift-8b

A chatbot handles 10,000 requests per day. Each request has 800 input tokens and 200 output tokens.

- Daily input: 10,000 x 800 = 8,000,000 tokens; 8 x $0.10 = $0.80
- Daily output: 10,000 x 200 = 2,000,000 tokens; 2 x $0.30 = $0.60
- Daily total: $0.80 + $0.60 = $1.40
- 30 days: 30 x $1.40 = **$42.00**

### Example 3: reasoning tokens on caramel-reason-120b

One request has 1,000 input tokens. The response has 500 visible output tokens and 3,000 reasoning tokens. Reasoning tokens are billed as output, so billed output is 500 + 3,000 = 3,500 tokens.

- Input: 1,000 / 1,000,000 x $2.50 = $0.0025
- Output: 3,500 / 1,000,000 x $10.00 = $0.035
- Per request: $0.0025 + $0.035 = $0.0375
- 1,000 such requests: 1,000 x $0.0375 = **$37.50**

Lowering `reasoning_effort` from medium to low usually reduces reasoning tokens and therefore cost.

### Example 4: prompt caching on caramel-core-70b

An app sends 1,000 requests. Each has 2,500 input tokens: a stable 2,000-token system prompt reported in `usage.cached_tokens`, plus 500 new tokens. Each response has 400 output tokens.

With caching:

- Cached input: 1,000 x 2,000 = 2,000,000 tokens; 2 x $0.15 = $0.30
- Uncached input: 1,000 x 500 = 500,000 tokens; 0.5 x $0.60 = $0.30
- Output: 1,000 x 400 = 400,000 tokens; 0.4 x $1.80 = $0.72
- Total: $0.30 + $0.30 + $0.72 = **$1.32**

Without caching:

- Input: 2,500,000 tokens; 2.5 x $0.60 = $1.50
- Output: $0.72
- Total: $1.50 + $0.72 = **$2.22**

Caching saves $2.22 - $1.32 = $0.90 here. The cache lives 5 minutes and is refreshed on each hit, so steady traffic keeps it warm. The first request with a new prefix is a cache miss and pays the full input price.

### Example 5: Batch API on caramel-core-70b

A nightly job classifies 10,000 documents. Each request has 1,500 input tokens and 500 output tokens.

- Input: 10,000 x 1,500 = 15,000,000 tokens
- Output: 10,000 x 500 = 5,000,000 tokens

Standard price:

- Input: 15 x $0.60 = $9.00
- Output: 5 x $1.80 = $9.00
- Total: **$18.00**

Batch price (50% discount):

- Input: 15 x $0.30 = $4.50
- Output: 5 x $0.90 = $4.50
- Total: **$9.00**

The batch saves $9.00, and batch requests do not count against RPM or TPM. Results arrive within 24 hours, and most batches finish in under 2 hours.

### Example 6: choosing a model by cost

For 1,000,000 input tokens and 1,000,000 output tokens:

- caramel-swift-8b: $0.10 + $0.30 = $0.40
- caramel-core-70b: $0.60 + $1.80 = $2.40
- caramel-reason-120b: $2.50 + $10.00 = $12.50

Use the smallest model that meets your quality needs.

Related sections: 35 How billing works; 23 Prompt caching; 22 Batch API; 13 Choosing the right model.

## 37. Invoices, payment methods, credits and spend limits

This section explains Caramel AI invoices, payment methods, prepaid credits and per-project spend limits for the Caramel Inference API, including the HTTP 402 errors they can trigger.

### Invoices

- Invoices are issued per organization on the 1st of each month, in USD.
- Billing is monthly in arrears: the invoice on the 1st covers the previous month's usage across all projects in the organization.
- VAT or GST is added based on the billing address on file. Keep the billing address correct to get the right tax treatment.
- For questions about an invoice, a dispute or a refund, email billing@caramel.example within 30 days of the invoice date.

### Payment methods

- **Card:** the standard payment method. The card is charged automatically when the invoice is issued on the 1st.
- **Invoice (Enterprise only):** Enterprise customers can pay by invoice with net 30 terms, arranged through their contract with sales@caramel.example.

Adding a payment method is also what moves an organization from the Free tier to the Developer tier (500 RPM, 500,000 TPM, 20 concurrent streams).

### Payment failure and the grace period

If a card charge fails:

1. Requests can return HTTP 402 with type `billing_error` and code `payment_failed`.
2. A 7-day grace period begins.
3. If the payment method is not fixed within 7 days, the organization drops to Free tier limits (20 RPM, 40,000 TPM, 2 concurrent streams, 200 requests per day).

Payment failure is the only reason a tier is downgraded. Once payment is restored, tier upgrades are automatic and checked hourly.

### Free trial credit

New organizations get a $5 trial credit that expires 30 days after sign-up. After that, requests return HTTP 402 `trial_expired` until a payment method is added. Test keys (`crml_test_`) stay free and keep working with caramel-swift-8b at 10 requests per minute.

### Prepaid credits

| Rule | Value |
|---|---|
| Purchase amount | $10 to $10,000 |
| Where to buy | Console |
| Order of use | Credits are used before the card |
| Expiry | 12 months after purchase |

Credits are useful for teams that want to cap card charges or budget in advance. Because they expire 12 months after purchase, buy amounts that match your expected usage for the year.

### Spend limits

Spend limits are set per project, as a monthly amount.

| Point | What happens |
|---|---|
| 80% of the monthly limit | An email alert is sent |
| 100% of the monthly limit | Requests in that project return HTTP 402 `spend_limit_reached` |
| Reset | 00:00 UTC on the 1st of the month, or immediately when you raise the limit |

Key facts about spend limits:

- They are per project, so a runaway job in one project does not block other projects.
- They return HTTP 402, not 429. Retrying with backoff will not help; raise the limit or wait for the monthly reset.
- They apply to all keys in the project.
- A good practice is to give each environment (development, staging, production) its own project with its own spend limit.

### The three 402 codes at a glance

| Code | Cause | Fix |
|---|---|---|
| `spend_limit_reached` | Project reached 100% of its monthly spend limit | Raise the limit, or wait for 00:00 UTC on the 1st |
| `payment_failed` | Card charge failed | Update the payment method within the 7-day grace period |
| `trial_expired` | $5 trial credit expired 30 days after sign-up | Add a payment method |

All three have error type `billing_error`. Do not retry them automatically.

### What you are not charged for

- Requests that fail with 4xx or 5xx, including 402 responses.
- Test key requests.
- POST /v1/moderations, which is free.

Streams cancelled by the client are billed for tokens generated up to cancellation.

Related sections: 35 How billing works; 36 Pricing; 38 Usage monitoring; 3 Organizations, projects and members.

## 38. Usage monitoring

This section explains how to monitor Caramel Inference API usage with the Caramel AI Console and the GET /v1/usage endpoint, and how to export usage data.

### Usage in the Console

Console → Usage at https://console.caramel.example shows token usage broken down by project, model, API key and day. The data is updated every 5 minutes, so very recent requests can take a few minutes to appear. You can export usage as CSV from the Console for spreadsheets or internal reporting.

The Console also shows request logs with metadata only: time, model, tokens, status and request id. Prompt and response content is never shown in Console request logs.

### The usage endpoint

```
GET /v1/usage?start=YYYY-MM-DD&end=YYYY-MM-DD&group_by=model|key|day
```

- `start` and `end` are dates in `YYYY-MM-DD` format.
- `group_by` accepts `model`, `key` or `day`.
- Data is available up to 13 months back.
- The key must have the `read_usage` or `full` scope. A key with only the default `inference` scope gets HTTP 403 `insufficient_scope`.

The `read_usage` scope allows GET /v1/usage only, so it is the safest choice for dashboards and cost-reporting scripts. It cannot send inference requests or manage keys.

### curl examples

In these examples, `CARAMEL_API_KEY` holds a key with the `read_usage` (or `full`) scope.

Usage for November 2026 grouped by model:

```bash
curl "https://api.caramel.example/v1/usage?start=2026-11-01&end=2026-11-30&group_by=model" \
  -H "Authorization: Bearer $CARAMEL_API_KEY"
```

Daily usage for the same period:

```bash
curl "https://api.caramel.example/v1/usage?start=2026-11-01&end=2026-11-30&group_by=day" \
  -H "Authorization: Bearer $CARAMEL_API_KEY"
```

Usage per API key, useful to find which service is using the most tokens:

```bash
curl "https://api.caramel.example/v1/usage?start=2026-11-01&end=2026-11-30&group_by=key" \
  -H "Authorization: Bearer $CARAMEL_API_KEY"
```

If your project's home region is eu-west or ap-south, call that region's base URL instead (https://eu-west.api.caramel.example/v1 or https://ap-south.api.caramel.example/v1). Calling another region's URL returns 403 `region_mismatch`.

### Per-request usage

Every chat completion response includes a `usage` object:

| Field | Meaning |
|---|---|
| `prompt_tokens` | Input tokens |
| `completion_tokens` | Output tokens |
| `reasoning_tokens` | Reasoning tokens (caramel-reason-120b), billed as output |
| `cached_tokens` | Input tokens served from the prompt cache, billed at 25% of the input price |
| `total_tokens` | Total tokens for the request |

For streaming, add `stream_options: {"include_usage": true}` to get usage in the final chunk. Logging these fields alongside the `X-Request-Id` lets you attribute cost to features or customers in your own system.

### Monitoring rate-limit headroom

Usage reports show what you spent; rate-limit headers show how close you are to throttling right now. Track `X-RateLimit-Remaining-Requests` and `X-RateLimit-Remaining-Tokens` in your metrics. Limits are per project and per model, for example 500 RPM and 500,000 TPM per model on the Developer tier.

### Alerts and spend control

- Set a monthly spend limit on each project. An email alert is sent at 80% of the limit.
- At 100%, requests return HTTP 402 `spend_limit_reached` until the limit is raised or the month resets at 00:00 UTC on the 1st.
- Combine the 80% alert with a daily GET /v1/usage check to catch unusual growth early.

### Reconciling usage with invoices

- Invoices are issued per organization on the 1st of each month in USD, covering the previous month.
- Console usage and GET /v1/usage are per project, model, key and day; add up all projects to match the organization invoice.
- Failed requests (4xx or 5xx) are not billed and do not add billable tokens.
- Cancelled streams are billed up to cancellation.
- For a discrepancy, email billing@caramel.example within 30 days of the invoice date and attach a CSV export.

Related sections: 35 How billing works; 37 Invoices, payment methods, credits and spend limits; 4 API keys; 29 Rate limits and usage tiers.

## 39. Data privacy, retention, security and compliance

This section explains how Caramel AI handles customer data sent to the Caramel Inference API, including training use, retention, Zero Data Retention, encryption, data residency and compliance certifications.

### Training

API inputs and outputs are not used to train models. This applies to every tier, including Free.

### Retention

| Option | What is stored | Availability |
|---|---|---|
| Default retention | Inputs and outputs are kept for 30 days for abuse monitoring, then deleted | All tiers |
| Zero Data Retention (ZDR) | Nothing is stored after the response | Enterprise only |

Batch results are kept for 30 days so you can download them. Idempotency keys are stored for 24 hours.

### Console request logs

Console request logs show metadata only: time, model, tokens, status and request id. They never show prompt content or response content. Team members with Console access can debug traffic without seeing your users' data.

### Encryption

- In transit: TLS 1.2 or higher.
- At rest: AES-256.

### Data residency and regions

A project has one home region, chosen at creation, that cannot be changed later. To move, create a new project in the other region.

| Region | Base URL |
|---|---|
| us-east (Virginia), default | https://api.caramel.example/v1 |
| eu-west (Frankfurt) | https://eu-west.api.caramel.example/v1 |
| ap-south (Mumbai) | https://ap-south.api.caramel.example/v1 |

EU data residency, meaning data is processed and stored only in eu-west, is available on the Scale and Enterprise tiers. Calling another region's URL with a project's key returns 403 `region_mismatch`.

### Compliance

- SOC 2 Type II.
- ISO 27001.
- A GDPR Data Processing Agreement (DPA) is available in the Console for all paid tiers (Developer, Scale and Enterprise).

### API key security

- Keys are shown only once at creation. Store them in a secret manager or environment variable (`CARAMEL_API_KEY`), never in source code or client-side apps.
- Use the narrowest scope: `inference` (the default) for chat, completions, embeddings and batches; `read_usage` for GET /v1/usage only; `full` only where key management is required.
- Set an optional expiry of 30, 90, 180 or 365 days. Expired keys return 401 `api_key_expired`.
- Revocation takes effect within 60 seconds globally.
- Leaked keys detected on public GitHub are revoked automatically and the organization owner is emailed.
- A project can have up to 20 active keys, so each service can get its own key and be revoked independently.
- Never send your API key to support. Send the `X-Request-Id` instead.

### End-user identifiers

The optional `user` field in chat completion requests carries an end-user id for abuse monitoring. Use an opaque internal id or a hash, not an email address or name.

### Content safety

All chat requests pass a content filter. Blocked output ends with `finish_reason: "content_filter"`. The free POST /v1/moderations endpoint returns category flags (hate, harassment, self_harm, sexual, violence, illicit) with scores from 0 to 1. Use of the API is governed by the Acceptable Use Policy at https://caramel.example/aup.

### Reporting a vulnerability

Report security vulnerabilities to security@caramel.example. Include steps to reproduce and any `X-Request-Id` values involved. Do not include live API keys in the report.

### Quick answers

- Does Caramel AI train on my prompts? No.
- How long are prompts kept? 30 days for abuse monitoring by default, then deleted; nothing on Enterprise with ZDR.
- Can I keep data in the EU? Yes, with an eu-west project on Scale or Enterprise.
- Where is the DPA? In the Console, for all paid tiers.

Related sections: 6 Base URLs, regions and data residency; 5 Authentication errors and API key security; 28 Content safety and moderation; 40 Support plans and contacting support.

## 40. Support plans and contacting support

This section explains Caramel AI support plans for the Caramel Inference API, the response targets for each usage tier, and what to include when you contact support.

### Support by tier

| Tier | Channel | First response target |
|---|---|---|
| Free | Community forum (https://community.caramel.example) | Best effort |
| Developer | Email support@caramel.example | 2 business days |
| Scale | Email plus Console chat | 1 business day |
| Enterprise | 24/7 phone, email and a shared Slack channel | P1 1 hour, P2 4 hours, P3 1 business day |

Your support plan follows your usage tier. Free organizations move to Developer support by adding a payment method. Scale is reached automatically after $500 cumulative paid spend and 14 days since first payment. Enterprise support comes with a contract from sales@caramel.example.

Enterprise tickets use severity levels P1, P2 and P3, with P1 as the most urgent and the fastest response target (1 hour).

### Other contacts

| Topic | Contact |
|---|---|
| Technical support | support@caramel.example (Developer and above) |
| Billing, invoices, disputes and refunds | billing@caramel.example (within 30 days of the invoice date for disputes and refunds) |
| Security vulnerabilities | security@caramel.example |
| Enterprise contracts, custom limits, ZDR | sales@caramel.example |
| Community questions | https://community.caramel.example |
| Documentation | https://docs.caramel.example |
| Service status | https://status.caramel.example |

### What to include in every ticket

Always include:

- **X-Request-Id:** the value of the `X-Request-Id` response header. It is also in `error.request_id` in error bodies.
- **Timestamp in UTC** of the failed or slow request.
- **Model**, for example caramel-core-70b.
- **Project id.**

Also helpful:

- The HTTP status and the `error.type` and `error.code`, for example 429 `rate_limit_exceeded` or 503 `model_overloaded`.
- The base URL and region you called.
- The SDK and version, for example the Python SDK `caramel-ai` 2.3.0.
- Whether the request was streaming.

Never send your API key to support. Support does not need it, and a key sent by email should be treated as leaked and revoked. Revocation takes effect within 60 seconds globally.

### Example ticket

```
Subject: Intermittent 503 model_overloaded on caramel-core-70b

Project id: <your project id>
Model: caramel-core-70b
Region: us-east (https://api.caramel.example/v1)
Time window (UTC): 2026-11-20 14:05 to 14:20
X-Request-Id examples: <id 1>, <id 2>, <id 3>
Streaming: yes
SDK: Python caramel-ai 2.3.0
Retry policy: exponential backoff with full jitter, base 1 s, cap 32 s, max 6 retries
```

### Before you contact support

- Check https://status.caramel.example for an active incident. Updates are posted every 30 minutes during incidents.
- Look up the error code. 400, 401, 403, 404 and 422 errors are caused by the request and should not be retried; the `error.param` and `error.message` fields usually explain the fix.
- For 402 errors (`spend_limit_reached`, `payment_failed`, `trial_expired`), check billing in the Console or contact billing@caramel.example.
- For 429 errors, read the `Retry-After` and `X-RateLimit-*` headers and review your tier's limits.

### SLA claims

Scale (99.5% monthly uptime) and Enterprise (99.9%) customers can claim service credits within 30 days through support. Free and Developer tiers have no SLA, and preview models such as caramel-vision-34b are excluded.

### What support cannot do

Support cannot look up or share prompt content from Console request logs, because the logs store metadata only (time, model, tokens, status, request id). With Zero Data Retention on Enterprise, nothing is stored after the response.

Related sections: 34 Reliability, SLA and status page; 31 Error codes reference; 41 Troubleshooting FAQ; 39 Data privacy, retention, security and compliance.

## 41. Troubleshooting FAQ

This section answers the most common Caramel Inference API problems customers report to Caramel AI support, with the exact error codes, limits and fixes.

### Why do I get 429 rate_limit_exceeded when I am below my RPM?

`rate_limit_exceeded` means either requests per minute (RPM) or tokens per minute (TPM) was exceeded, so you can hit it on TPM while RPM is fine. TPM is counted at admission time as prompt tokens plus `max_tokens`, then corrected after completion. A request with `max_tokens: 8192` reserves 8,192 output tokens even if it uses 200. Lower `max_tokens` to what you need. Also remember that limits are per project and per model, and caramel-reason-120b gets one fifth of the tier values (for example 100 RPM and 100,000 TPM on Developer). Check `X-RateLimit-Remaining-Tokens` and wait the `Retry-After` seconds before retrying.

### Why do I get 429 concurrency_limit_exceeded?

You have more streaming responses open at the same time than your tier allows. The limits are 2 concurrent streams on Free, 20 on Developer and 100 on Scale; Enterprise limits are custom. This is separate from RPM, so you can hit it with only a few requests per minute if each stream runs a long time. Fixes: queue streams on the client, close streams you no longer need, lower `max_tokens` so streams finish sooner, or move bulk work to the Batch API, which does not count against RPM or TPM. The error is HTTP 429 with type `rate_limit_error`; honor `Retry-After`.

### I am on the Free tier and get 429 daily_limit_exceeded. When does it reset?

The Free tier allows 200 requests per day. After the 200th request, further requests return HTTP 429 `daily_limit_exceeded` until the counter resets at 00:00 UTC. Retrying with backoff before then will not help. To remove the daily cap, add a payment method in the Console at https://console.caramel.example. That moves the organization to the Developer tier, which has no daily request cap and allows 500 RPM, 500,000 TPM and 20 concurrent streams per project and model. Tier upgrades are checked hourly.

### Why did my requests suddenly start returning 402 trial_expired?

New organizations get a $5 trial credit that expires 30 days after sign-up. After that date, requests return HTTP 402 with type `billing_error` and code `trial_expired`, even if part of the $5 is unused. The fix is to add a payment method in the Console, which also moves you to the Developer tier. Do not retry 402 errors automatically; they will keep failing until billing is fixed. Test keys (prefix `crml_test_`) remain free and keep working with caramel-swift-8b at 10 requests per minute.

### Why do I get 402 spend_limit_reached?

The project has reached 100% of its monthly spend limit. Spend limits are per project, so other projects in the organization are not affected. An email alert is sent at 80% of the limit. Requests in the project return HTTP 402 `spend_limit_reached` until you raise the limit or the month resets at 00:00 UTC on the 1st. This is a billing error, not a rate limit, so it is never a 429 and retrying with backoff will not help. Raise the limit in the Console if the spend is expected, or investigate usage with Console → Usage or GET /v1/usage.

### My card payment failed. What happens to my account?

When a charge fails, requests can return HTTP 402 `payment_failed`. You have a 7-day grace period to update the payment method in the Console. If it is not fixed within 7 days, the organization drops to Free tier limits: 20 RPM, 40,000 TPM, 2 concurrent streams and 200 requests per day. Payment failure is the only way a tier is downgraded. Once payment works again, tier upgrades are automatic and checked hourly. For questions about the charge, email billing@caramel.example.

### Why do I get 401 invalid_api_key with a key that worked yesterday?

The most common causes are that the key was revoked, or that it was leaked and auto-revoked. Revocation takes effect within 60 seconds globally, and keys detected on public GitHub are revoked automatically with an email to the organization owner. If the key had an expiry (30, 90, 180 or 365 days), you get 401 `api_key_expired` instead. A missing header returns `missing_api_key`. Check that you send `Authorization: Bearer <key>` and that `CARAMEL_API_KEY` holds the full key, including the `crml_live_` or `crml_test_` prefix. Create a new key in Console → Project → Settings → API keys.

### Why do I get 403 region_mismatch?

Each project has one home region chosen at creation, and its keys work only with that region's base URL. Calling another region returns HTTP 403 `region_mismatch`. Use the matching URL: https://api.caramel.example/v1 for us-east (Virginia, the default), https://eu-west.api.caramel.example/v1 for eu-west (Frankfurt), or https://ap-south.api.caramel.example/v1 for ap-south (Mumbai). A project's region cannot be changed later. If you need a different region, create a new project there and create new keys in it.

### Why does GET /v1/usage return 403 insufficient_scope?

GET /v1/usage requires a key with the `read_usage` or `full` scope. New keys get the `inference` scope by default, which covers chat, completions, embeddings and batches but not usage reports. Create a separate key with the `read_usage` scope for dashboards and reporting scripts. That scope allows GET /v1/usage only, so it cannot send inference requests or manage keys if it leaks. A project can have up to 20 active keys. Usage data is available up to 13 months back.

### Why do I get 404 model_retired for caramel-core-v1?

caramel-core-v1 was deprecated on 2026-07-01 and retires on 2026-12-31. Deprecated models keep working until the retirement date; after retirement, requests return HTTP 404 `model_retired`. Migrate to caramel-core-70b, which has a 131,072-token context window and 8,192 max output tokens. You can also use the alias `caramel-core-latest`, which points to caramel-core-70b. Caramel AI gives at least 90 days notice of deprecations by email and in the changelog. A different error, 404 `model_not_found`, means the model id is misspelled; check GET /v1/models.

### Why do I get 422 context_length_exceeded?

The input does not fit the model's context window. The windows are 32,768 tokens for caramel-swift-8b, 131,072 for caramel-core-70b, 200,000 for caramel-reason-120b, and 65,536 for caramel-coder-34b and caramel-vision-34b. caramel-embed-v2 accepts up to 8,192 tokens per input. Fixes: trim old conversation turns, summarize long history, shorten retrieved documents, or switch to a model with a larger window. This error should not be retried unchanged. Note that the separate 413 `payload_too_large` error means the request body exceeded 10 MB.

### Why do I get 422 max_tokens_too_large?

`max_tokens` cannot exceed the model's max output. The limits are 4,096 for caramel-swift-8b, 8,192 for caramel-core-70b, 16,384 for caramel-reason-120b (including reasoning tokens), 8,192 for caramel-coder-34b and 4,096 for caramel-vision-34b. Lower `max_tokens` to the limit or below. If you omit `max_tokens`, the default is 1024. Keeping `max_tokens` close to what you really need also helps your TPM limit, because TPM counts prompt tokens plus `max_tokens` at admission time.

### Why does my non-streaming request fail with 504 gateway_timeout?

Non-streaming requests have a server-side maximum duration of 600 seconds. If generation takes longer, the API returns HTTP 504 with type `timeout_error` and code `gateway_timeout`. This most often happens with caramel-reason-120b at `reasoning_effort: "high"` and large `max_tokens`. Fixes: use `stream: true`, lower `max_tokens`, lower `reasoning_effort`, or use the Batch API for offline work. A 504 can be retried, and failed requests are not billed. Also set your client read timeout to 120 seconds for normal requests and 300 seconds for caramel-reason-120b at high effort.

### Why does my stream stop after about a minute with no tokens?

The server closes a stream if no token is produced for 60 seconds (`stream_idle_timeout`). The `: keep-alive` heartbeat comment sent every 15 seconds keeps the connection open but does not count as a token. Recommended client settings for streams are a first-token timeout of 30 seconds and an idle timeout of 60 seconds. If a stream closes this way, retry the request with backoff. If it keeps happening, check https://status.caramel.example and send the `X-Request-Id`, UTC timestamp, model and project id to support.

### How do I detect an error that happens in the middle of a stream?

Once a stream has started, the HTTP status is already 200, so you cannot rely on it. An error after streaming started arrives as an event `data: {"error": {...}}` followed by `data: [DONE]`. Parse every `data:` line and check for an `error` object before reading `choices[0].delta.content`. Ignore comment lines that begin with `:`, such as `: keep-alive`. The error object has the usual fields `type`, `code`, `message`, `param` and `request_id`. Show a friendly message with a retry option, and log the `request_id`.

### Why are my responses cut off in the middle of a sentence?

Check `choices[].finish_reason`. If it is `length`, the response hit `max_tokens`. The default `max_tokens` is 1024, which is shorter than many long answers. Raise `max_tokens` up to the model's max output (4,096 for caramel-swift-8b, 8,192 for caramel-core-70b, 16,384 for caramel-reason-120b including reasoning tokens). On caramel-reason-120b, reasoning tokens use the same budget, so a high `reasoning_effort` can leave little room for the visible answer. Other finish reasons are `stop` (normal end), `tool_calls` and `content_filter`.

### Why did my response end with finish_reason content_filter?

All chat requests pass through a content filter. When output is blocked, the response ends with `finish_reason: "content_filter"`. Review the request against the Acceptable Use Policy at https://caramel.example/aup. To screen user input before sending it to a chat model, call POST /v1/moderations, which is free and returns category flags (hate, harassment, self_harm, sexual, violence, illicit) with scores from 0 to 1. You can also pass the optional `user` field with an end-user id so abuse can be traced to one end user rather than your whole application.

### Am I charged for failed requests or cancelled streams?

Requests that fail with any 4xx or 5xx status are not billed. That includes 429 rate limits, 402 billing errors, 422 validation errors and 504 timeouts. Streams that you cancel from the client are different: you are billed for the tokens generated up to cancellation. Requests made with test keys (`crml_test_`) are free, and POST /v1/moderations is free. If you think you were charged incorrectly, email billing@caramel.example within 30 days of the invoice date.

### Why is my caramel-reason-120b bill higher than I expected?

caramel-reason-120b generates reasoning tokens before its answer, and reasoning tokens are billed as output tokens at $10.00 per 1 million. They appear in `usage.reasoning_tokens`. For example, a request with 1,000 input tokens, 500 visible output tokens and 3,000 reasoning tokens costs 1,000 / 1,000,000 x $2.50 + 3,500 / 1,000,000 x $10.00 = $0.0025 + $0.035 = $0.0375. To reduce cost, lower `reasoning_effort` (low, medium or high; default medium), cap `max_tokens`, or use caramel-core-70b ($0.60 input, $1.80 output) for tasks that do not need step-by-step reasoning.

### Why is usage.cached_tokens always 0?

Prompt caching is automatic but has conditions. The prompt prefix must be identical across requests and at least 1,024 tokens long. The cache lives 5 minutes and is refreshed on each hit, so requests spaced further apart miss it. Caching works on caramel-swift-8b, caramel-core-70b and caramel-reason-120b. Common causes of misses: a timestamp or user name at the start of the system prompt, reordered tool definitions, or a short system prompt under 1,024 tokens. Put stable content first and variable content last. Cached input is billed at 25% of the input price, for example $0.15 instead of $0.60 per 1 million on caramel-core-70b.

### When will my organization move to the Scale tier?

The upgrade to Scale is automatic when both conditions are met: $500 cumulative paid spend and at least 14 days since your first payment. Tier upgrades are checked hourly, so the change appears within about an hour after both conditions are true. Scale allows 3,000 RPM, 4,000,000 TPM and 100 concurrent streams per project and model (one fifth of that for caramel-reason-120b), adds EU data residency, a 99.5% SLA, and email plus Console chat support with a 1 business day response target. For custom limits, contact sales@caramel.example about Enterprise.

### Why does my test key fail with caramel-core-70b?

Test keys (prefix `crml_test_`) only work with caramel-swift-8b. They are free, limited to 10 requests per minute, and return real responses marked `"test": true`. To call caramel-core-70b, caramel-reason-120b or other models, create a production key (prefix `crml_live_`) in Console → Project → Settings → API keys. The key is shown only once at creation, so store it in a secret manager or the `CARAMEL_API_KEY` environment variable. Production keys use the project's usage tier limits.

### What is the price of caramel-embed-v2, caramel-coder-34b or caramel-vision-34b?

Prices for caramel-embed-v2, caramel-coder-34b and caramel-vision-34b are published only on https://caramel.example/pricing. Check that page for current rates. The documentation lists prices for three models only, in USD per 1 million tokens: caramel-swift-8b ($0.10 input, $0.30 output, $0.025 cached input), caramel-core-70b ($0.60, $1.80, $0.15) and caramel-reason-120b ($2.50, $10.00, $0.625). The Batch API gives a 50% discount on input and output. For Enterprise pricing, contact sales@caramel.example.

### Why do I get 409 idempotency_conflict?

You reused an `Idempotency-Key` header with a request body that differs from the original request. Idempotency keys are stored for 24 hours, and the same key with a different body returns HTTP 409 with type `conflict_error` and code `idempotency_conflict`. Generate a new key, for example a UUID, for each logical request, and reuse it only when retrying that exact request after a timeout or 5xx error. Do not retry a 409 unchanged.

### What should I include when I contact support?

Always include the `X-Request-Id` response header value (also in `error.request_id`), the timestamp in UTC, the model and the project id. Adding the HTTP status, `error.code`, region and SDK version speeds things up. Never send your API key to support. Channels depend on your tier: Free uses the community forum at https://community.caramel.example (best effort), Developer emails support@caramel.example (2 business days), Scale uses email plus Console chat (1 business day), and Enterprise has 24/7 phone, email and a shared Slack channel (P1 1 hour, P2 4 hours, P3 1 business day).

Related sections: 31 Error codes reference; 30 Handling 429 errors and retries; 37 Invoices, payment methods, credits and spend limits; 40 Support plans and contacting support.

## 42. Glossary

This section defines the terms used throughout the Caramel AI documentation for the Caramel Inference API.

- **API key:** a secret credential sent as `Authorization: Bearer <key>`. Production keys start with `crml_live_`, test keys with `crml_test_`. A project can have up to 20 active keys.
- **Base URL:** the root address for API calls, for example https://api.caramel.example/v1 for us-east.
- **Batch API:** asynchronous processing of up to 50,000 requests or 200 MB per JSONL file, with results within 24 hours at a 50% discount, not counted against RPM or TPM.
- **Caramel-Version:** an optional header that pins API behavior to a dated version. The latest dated version is 2026-09-01.
- **Cached input:** input tokens served from the prompt cache, billed at 25% of the input price and reported in `usage.cached_tokens`.
- **Concurrent streams:** the number of streaming responses open at once: 2 on Free, 20 on Developer, 100 on Scale, custom on Enterprise.
- **Console:** the web dashboard at https://console.caramel.example for projects, keys, usage, billing and spend limits.
- **Context window:** the maximum number of tokens a model can take in one request, for example 131,072 for caramel-core-70b.
- **Data Processing Agreement (DPA):** the GDPR agreement available in the Console for all paid tiers.
- **Deprecation:** notice that a model will be retired. Caramel AI gives at least 90 days notice by email and changelog.
- **Embedding:** a vector representation of text from caramel-embed-v2, 1,024 dimensions by default (256 or 512 optional), L2-normalized.
- **Exponential backoff with full jitter:** a retry strategy that waits a random time up to a doubling bound; Caramel AI recommends base 1 s, factor 2, cap 32 s, max 6 retries.
- **finish_reason:** why generation stopped: `stop`, `length`, `tool_calls` or `content_filter`.
- **Home region:** the region chosen when a project is created (us-east, eu-west or ap-south). It cannot be changed.
- **Idempotency-Key:** a POST header that prevents duplicate processing on retries. Keys are stored 24 hours.
- **max_tokens:** the maximum number of output tokens for a request. Default 1024; cannot exceed the model's max output.
- **Moderations endpoint:** POST /v1/moderations, a free endpoint returning category flags with scores from 0 to 1.
- **Organization:** the top-level account. Billing is per organization, and it contains projects.
- **Preview model:** a model offered before general availability and excluded from the SLA, such as caramel-vision-34b.
- **Project:** a container inside an organization with its own API keys, rate limits, usage, spend limit and home region.
- **Prompt caching:** automatic reuse of identical prompt prefixes of at least 1,024 tokens, with a 5-minute cache lifetime refreshed on each hit.
- **Reasoning effort:** the `reasoning_effort` parameter (low, medium or high; default medium), available only on caramel-reason-120b.
- **Reasoning tokens:** internal step-by-step tokens from caramel-reason-120b, billed as output tokens and reported in `usage.reasoning_tokens`.
- **Retirement:** the date after which a model stops working and returns 404 `model_retired`.
- **Retry-After:** a response header on HTTP 429 giving the number of seconds to wait before retrying.
- **RPM (requests per minute):** the per-project, per-model request rate limit, for example 500 on Developer.
- **Scope:** the permissions of an API key: `inference` (default), `read_usage` or `full`.
- **Server-sent events (SSE):** the streaming format used with `stream: true`, with `data:` lines ending in `data: [DONE]`.
- **Service credit:** compensation for missed SLA uptime, claimed within 30 days through support.
- **SLA:** the monthly uptime commitment: 99.9% on Enterprise, 99.5% on Scale, none on Free and Developer.
- **Spend limit:** a monthly cap per project. An email alert is sent at 80%, and at 100% requests return 402 `spend_limit_reached`.
- **Status page:** https://status.caramel.example, with email, RSS and webhook subscriptions and updates every 30 minutes during incidents.
- **Stream idle timeout:** the server closes a stream after 60 seconds without a token.
- **Test key:** a free `crml_test_` key that works only with caramel-swift-8b at 10 requests per minute; responses are marked `"test": true`.
- **TPM (tokens per minute):** the per-project, per-model token rate limit, counted as prompt tokens plus `max_tokens` at admission.
- **TTFT (time to first token):** the delay before the first token arrives, about 150 ms for caramel-swift-8b and 350 ms for caramel-core-70b at p50.
- **Usage tier:** the level that sets rate limits: Free, Developer, Scale or Enterprise.
- **X-Request-Id:** a header on every response that identifies the request. Include it in support tickets.
- **Zero Data Retention (ZDR):** an Enterprise option where nothing is stored after the response.

Related sections: 8 Model catalog overview; 29 Rate limits and usage tiers; 31 Error codes reference; 41 Troubleshooting FAQ.

## 43. Changelog 2026

This section lists the 2026 changes to the Caramel Inference API and Caramel AI platform, in date order, with what each change means for existing integrations.

### Summary table

| Date | Change |
|---|---|
| 2026-02-10 | caramel-reason-120b general availability |
| 2026-04-02 | Prompt caching launched (automatic) |
| 2026-05-20 | ap-south (Mumbai) region launched |
| 2026-07-01 | caramel-core-v1 deprecated (retirement 2026-12-31) |
| 2026-08-15 | caramel-vision-34b preview |
| 2026-09-01 | API dated version 2026-09-01 (adds `reasoning_tokens` to usage, `json_schema` response format GA) |
| 2026-10-12 | Concurrent stream limits raised (Developer 10 to 20) |
| 2026-11-03 | SDKs 2.3.0 (Python, JavaScript, Java) with automatic Retry-After handling |

### 2026-02-10: caramel-reason-120b general availability

caramel-reason-120b became generally available. It is a chat model with step-by-step reasoning, a 200,000-token context window and a max output of 16,384 tokens including reasoning tokens. It accepts `reasoning_effort` with values low, medium (default) and high. Typical time to first token is about 1.2 seconds at low effort and several seconds at high effort. Its rate limits are one fifth of the tier values, for example 100 RPM and 100,000 TPM on Developer. Current pricing is $2.50 input, $10.00 output and $0.625 cached input per 1 million tokens, and reasoning tokens are billed as output.

### 2026-04-02: prompt caching launched

Prompt caching became automatic for identical prompt prefixes of at least 1,024 tokens on caramel-swift-8b, caramel-core-70b and caramel-reason-120b. No code change is needed. The cache lifetime is 5 minutes and is refreshed on each hit. Hits appear in `usage.cached_tokens`, and cached input is billed at 25% of the input price.

### 2026-05-20: ap-south (Mumbai) region launched

A third region, ap-south in Mumbai, launched at https://ap-south.api.caramel.example/v1, joining us-east (Virginia, https://api.caramel.example/v1) and eu-west (Frankfurt, https://eu-west.api.caramel.example/v1). A project's home region is chosen at creation and cannot be changed, so existing projects stay in their region. To use ap-south, create a new project there. Calling a region other than the project's home region returns 403 `region_mismatch`.

### 2026-07-01: caramel-core-v1 deprecated

caramel-core-v1 was deprecated and will be retired on 2026-12-31. It keeps working until the retirement date. After retirement, requests return 404 `model_retired`. Migrate to caramel-core-70b (131,072-token context window, 8,192 max output), or use the alias `caramel-core-latest`, which points to caramel-core-70b. Caramel AI's deprecation policy is at least 90 days notice by email and changelog.

### 2026-08-15: caramel-vision-34b preview

caramel-vision-34b launched as a preview. It accepts image input in PNG, JPEG and WebP, with up to 5 images per request and up to 2 MB per image, and has a 65,536-token context window and 4,096 max output tokens. As a preview model it is not covered by the SLA. Its prices are published only on https://caramel.example/pricing.

### 2026-09-01: API dated version 2026-09-01

A new dated API version, 2026-09-01, was released and is the latest dated version. It adds `reasoning_tokens` to the `usage` object and makes the `json_schema` response format generally available (`response_format: {"type": "json_schema", "json_schema": {...}}`). Send the header `Caramel-Version: 2026-09-01` to pin your integration to this behavior. The path version remains `v1`.

### 2026-10-12: concurrent stream limits raised

The Developer tier's concurrent stream limit was raised from 10 to 20. Current limits are 2 concurrent streams on Free, 20 on Developer, 100 on Scale, and custom on Enterprise. Exceeding the limit returns HTTP 429 `concurrency_limit_exceeded`.

### 2026-11-03: SDKs 2.3.0

The Python (`pip install caramel-ai`), JavaScript/TypeScript (`npm install @caramel-ai/sdk`) and Java (`ai.caramel:caramel-java:2.3.0`) SDKs reached version 2.3.0. All three now handle the `Retry-After` header automatically. The Python SDK retries 2 times by default (configurable with `max_retries`) and has a default timeout of 120 seconds. The JavaScript SDK requires Node 18 or later, and the Java SDK requires Java 17 or later.

### Upcoming dates

- **2026-12-31:** caramel-core-v1 retirement. Requests will return 404 `model_retired`.
- **2027-06-30:** end of support for the deprecated legacy endpoint POST /v1/completions. Move to POST /v1/chat/completions.

Subscribe to https://status.caramel.example for incidents and watch deprecation emails for model changes.

Related sections: 14 Model lifecycle; 11 caramel-reason-120b; 23 Prompt caching; 6 Base URLs, regions and data residency.
