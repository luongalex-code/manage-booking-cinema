import assert from "node:assert/strict";
import { createHmac } from "node:crypto";
import test from "node:test";
import { handleWebhook } from "./webhook.mjs";

const secret = "local-only-webhook-test-secret";
const now = Date.parse("2026-12-02T10:00:00Z");
const code = "DKT0123456789ABCDEF0123";
const transfer = {
  id: 501, gateway: "VietinBank", transactionDate: "2026-12-02 17:00:00",
  accountNumber: "000000000001", code: null, content: `BANK PREFIX-SEVQR ${code}`,
  transferType: "in", transferAmount: 90_000, referenceCode: "TEST-501",
};

function signedRequest(data, { timestamp = now / 1000, tamper = false, rawBody } = {}) {
  const raw = rawBody ?? JSON.stringify(data, null, 2);
  const signature = createHmac("sha256", secret).update(`${timestamp}.${raw}`).digest("hex");
  return new Request("https://example.test/webhook", {
    method: "POST",
    headers: {
      "Content-Type": "application/json",
      "X-SePay-Timestamp": String(timestamp),
      "X-SePay-Signature": `sha256=${signature}`,
    },
    body: tamper ? raw.replace("90000", "90001") : raw,
  });
}

test("verifies raw JSON and extracts a code after a bank prefix", async () => {
  let stored;
  const response = await handleWebhook(signedRequest(transfer), {
    secret, now, apply: async (value) => { stored = value; },
  });
  assert.equal(response.status, 200);
  assert.deepEqual(await response.json(), { success: true });
  assert.equal(stored.p_code, code);
  assert.equal(stored.p_event_id, "501");
  assert.equal(stored.p_amount, 90_000);
  assert.equal(stored.p_paid_at, "2026-12-02T10:00:00.000Z");
});

test("rejects modified bodies and stale signatures before reaching the database", async () => {
  for (const options of [{ tamper: true }, { timestamp: now / 1000 - 301 }]) {
    const result = await handleWebhook(signedRequest(transfer, options), {
      secret, now, apply: async () => assert.fail("unexpected database call"),
    });
    assert.equal(result.status, 401);
  }
});

test("acknowledges a signed dashboard probe without calling the database", async () => {
  for (const sample of [{ ...transfer, id: 0 }, { id: 0, transferType: "in" }]) {
    const result = await handleWebhook(signedRequest(sample), {
      secret, now, apply: async () => assert.fail("sample must not reach the database"),
    });
    assert.equal(result.status, 200);
    assert.deepEqual(await result.json(), { success: true });
  }
});

test("rejects an unsigned or tampered dashboard probe before considering its ID", async () => {
  const sample = { ...transfer, id: 0 };
  const unsigned = signedRequest(sample);
  unsigned.headers.delete("X-SePay-Signature");
  for (const request of [unsigned, signedRequest(sample, { tamper: true })]) {
    const result = await handleWebhook(request, {
      secret, now, apply: async () => assert.fail("sample must not reach the database"),
    });
    assert.equal(result.status, 401);
  }
});

test("still rejects malformed incoming transfers and JSON with HTTP 400", async () => {
  const requests = [
    signedRequest(transfer, { rawBody: "{" }),
    signedRequest([]),
    signedRequest({ ...transfer, transferType: "other" }),
    signedRequest({ ...transfer, id: -1 }),
    signedRequest({ ...transfer, id: "0" }),
    signedRequest({ ...transfer, id: undefined }),
    signedRequest({ ...transfer, transferAmount: 0 }),
    signedRequest({ ...transfer, accountNumber: 123 }),
    signedRequest({ ...transfer, gateway: "" }),
  ];
  for (const request of requests) {
    const result = await handleWebhook(request, {
      secret, now, apply: async () => assert.fail("invalid request must not reach the database"),
    });
    assert.equal(result.status, 400);
    assert.deepEqual(await result.json(), { success: false });
  }
});

test("ignores outgoing transfers, malformed codes and conflicting candidate codes", async () => {
  for (const value of [
    { ...transfer, transferType: "out" },
    { ...transfer, content: `SEVQR ${code}A` },
    { ...transfer, code: "DKT00000000000000000000" },
  ]) {
    const result = await handleWebhook(signedRequest(value), {
      secret, now, apply: async () => assert.fail("unexpected database call"),
    });
    assert.equal(result.status, 200);
  }
});

test("returns retryable failure if the transfer cannot be committed", async () => {
  const result = await handleWebhook(signedRequest(transfer), {
    secret, now, apply: async () => { throw new Error("database unavailable"); },
  });
  assert.equal(result.status, 503);
  assert.deepEqual(await result.json(), { success: false });
});
