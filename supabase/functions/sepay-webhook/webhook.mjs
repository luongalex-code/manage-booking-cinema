const encoder = new TextEncoder();
const paymentCode = /^DKT[0-9A-F]{20}$/;

function readCode(body) {
  const content = typeof body.content === "string" ? body.content.toUpperCase() : "";
  const matches = new Set(Array.from(
    content.matchAll(/SEVQR\s*(DKT[0-9A-F]{20})(?![A-Z0-9])/g), (match) => match[1],
  ));
  const reported = typeof body.code === "string" ? body.code.trim().toUpperCase() : "";
  if (paymentCode.test(reported)) matches.add(reported);
  return matches.size === 1 ? matches.values().next().value : null;
}

function readPaidAt(value) {
  if (typeof value !== "string" || !/^\d{4}-\d{2}-\d{2} \d{2}:\d{2}:\d{2}$/.test(value)) return null;
  const localTime = value.replace(" ", "T");
  const date = new Date(`${localTime}+07:00`);
  if (!Number.isFinite(date.getTime())) return null;
  const roundTrip = new Date(date.getTime() + 7 * 3_600_000).toISOString().slice(0, 19);
  return roundTrip === localTime ? date.toISOString() : null;
}

async function validSignature(request, bytes, secret, now) {
  const timestamp = request.headers.get("X-SePay-Timestamp") ?? "";
  const signature = /^sha256=([a-f0-9]{64})$/i.exec(request.headers.get("X-SePay-Signature") ?? "");
  if (!/^\d{10}$/.test(timestamp) || Math.abs(now / 1000 - Number(timestamp)) > 300 || !signature) {
    return false;
  }
  const prefix = encoder.encode(`${timestamp}.`);
  const signed = new Uint8Array(prefix.length + bytes.length);
  signed.set(prefix);
  signed.set(bytes, prefix.length);
  const key = await crypto.subtle.importKey(
    "raw", encoder.encode(secret), { name: "HMAC", hash: "SHA-256" }, false, ["verify"],
  );
  const hash = Uint8Array.from(signature[1].match(/../g), (pair) => Number.parseInt(pair, 16));
  return crypto.subtle.verify("HMAC", key, hash, signed);
}

export async function handleWebhook(request, { secret, apply, now = Date.now() }) {
  const reply = (status) => Response.json({ success: status === 200 }, { status });
  const badRequest = (reason) => {
    console.warn("SePay webhook rejected", { status: 400, reason });
    return reply(400);
  };
  if (request.method !== "POST") return reply(405);
  if (!secret) return reply(503);
  if (request.headers.get("content-type")?.split(";")[0].trim() !== "application/json") return reply(415);
  if (Number(request.headers.get("content-length")) > 16_384) return reply(413);
  const bytes = new Uint8Array(await request.arrayBuffer());
  if (bytes.length > 16_384) return reply(413);
  if (!(await validSignature(request, bytes, secret, now))) return reply(401);

  let body;
  try {
    body = JSON.parse(new TextDecoder("utf-8", { fatal: true }).decode(bytes));
  } catch {
    return badRequest("INVALID_JSON");
  }
  if (!body || typeof body !== "object" || Array.isArray(body)) return badRequest("INVALID_JSON_OBJECT");

  // SePay's signed dashboard probe can use ID zero. Acknowledge delivery only.
  if (body.id === 0) {
    console.info("SePay webhook ignored", { reason: "NON_TRANSACTION_ID_ZERO" });
    return reply(200);
  }

  if (body.transferType === "out") return reply(200);
  if (body.transferType !== "in") return badRequest("INVALID_TRANSFER_TYPE");
  if (!Number.isSafeInteger(body.id) || body.id <= 0) return badRequest("INVALID_TRANSACTION_ID");
  if (!Number.isSafeInteger(body.transferAmount) || body.transferAmount <= 0) return badRequest("INVALID_AMOUNT");
  if (typeof body.accountNumber !== "string" || !/^\d{1,30}$/.test(body.accountNumber)) {
    return badRequest("INVALID_ACCOUNT_NUMBER");
  }
  if (typeof body.gateway !== "string" || !body.gateway || body.gateway.length > 64) {
    return badRequest("INVALID_GATEWAY");
  }

  const code = readCode(body);
  if (!code) return reply(200);
  try {
    // Acknowledge only after the database commits the receipt and any booking changes.
    await apply({
      p_event_id: String(body.id),
      p_account_number: body.accountNumber,
      p_gateway: body.gateway,
      p_amount: body.transferAmount,
      p_code: code,
      p_paid_at: readPaidAt(body.transactionDate),
      p_reference: typeof body.referenceCode === "string" ? body.referenceCode.slice(0, 120) : null,
    });
    return reply(200);
  } catch {
    console.error("SePay receipt could not be committed", { eventId: body.id });
    return reply(503);
  }
}
