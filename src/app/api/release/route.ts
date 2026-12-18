import { createHash } from "node:crypto";
import { createReadStream } from "node:fs";
import { stat } from "node:fs/promises";
import { join } from "node:path";
export const dynamic = "force-dynamic";
export async function GET() {
  const path = join(process.cwd(), "public", "LiveTranslate.apk");
  const hash = createHash("sha256");
  for await (const chunk of createReadStream(path)) hash.update(chunk);
  return Response.json(
    {
      version: "1.0.0",
      bytes: (await stat(path)).size,
      sha256: hash.digest("hex"),
    },
    { headers: { "Cache-Control": "public,max-age=300" } },
  );
}
