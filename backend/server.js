import express from "express";
import cors from "cors";
import dotenv from "dotenv";

dotenv.config();
const app = express();
app.use(cors());
app.use(express.json({ limit: "32kb" }));

const PORT = Number(process.env.PORT || 3000);
const KEY = process.env.KLING_API_KEY;
const BASE = (process.env.KLING_BASE_URL || "https://api-singapore.klingai.com").replace(/\/$/, "");

function authHeaders() {
  if (!KEY) throw new Error("Server is missing KLING_API_KEY. Configure it in the host environment.");
  return { Authorization: `Bearer ${KEY}`, "Content-Type": "application/json" };
}

app.get("/health", (_req, res) => res.json({ ok: true, service: "Roblox AI Studio backend" }));

app.post("/api/generate", async (req, res) => {
  try {
    const { prompt, aspectRatio = "9:16", duration = 5, resolution = "1080p" } = req.body || {};
    if (typeof prompt !== "string" || prompt.trim().length < 5 || prompt.length > 2500)
      return res.status(400).json({ error: "Prompt must be 5–2500 characters." });
    if (!["9:16", "16:9", "1:1"].includes(aspectRatio))
      return res.status(400).json({ error: "Unsupported aspect ratio." });
    if (![3,4,5,6,7,8,9,10,11,12,13,14,15].includes(Number(duration)))
      return res.status(400).json({ error: "Choose a duration from 3 to 15 seconds." });
    if (!["720p", "1080p", "4k"].includes(resolution))
      return res.status(400).json({ error: "Unsupported resolution." });

    const response = await fetch(`${BASE}/text-to-video/kling-4.0`, {
      method: "POST",
      headers: authHeaders(),
      body: JSON.stringify({
        prompt: prompt.trim(),
        settings: { duration: Number(duration), resolution, aspect_ratio: aspectRatio },
        options: { watermark_info: { enabled: false } }
      })
    });
    const data = await response.json();
    if (!response.ok || data.code !== 0 || !data.data?.id)
      return res.status(response.status || 502).json({ error: data.message || "Kling could not create the task." });
    res.json({ taskId: data.data.id, status: data.data.status || "submitted" });
  } catch (err) {
    res.status(500).json({ error: err.message || "Unexpected server error." });
  }
});

app.get("/api/tasks/:id", async (req, res) => {
  try {
    const id = String(req.params.id || "");
    if (!/^[A-Za-z0-9_-]+$/.test(id)) return res.status(400).json({ error: "Invalid task ID." });
    const response = await fetch(`${BASE}/tasks?task_ids=${encodeURIComponent(id)}`, { headers: authHeaders() });
    const data = await response.json();
    if (!response.ok || data.code !== 0)
      return res.status(response.status || 502).json({ error: data.message || "Could not check task." });
    const task = (data.data || []).find(x => x.id === id);
    if (!task) return res.status(404).json({ error: "Task not found." });
    const video = (task.outputs || []).find(x => x.type === "video");
    res.json({
      taskId: task.id, status: task.status, message: task.message || "",
      videoUrl: task.status === "succeeded" ? (video?.url || null) : null
    });
  } catch (err) {
    res.status(500).json({ error: err.message || "Unexpected server error." });
  }
});

app.listen(PORT, () => console.log(`Roblox AI Studio backend listening on ${PORT}`));
