export function extractYouTubeVideoId(url) {
  if (!url) return null;
  const cleaned = String(url).trim();
  const patterns = [
    /(?:youtube\.com\/watch\?v=|youtu\.be\/|youtube\.com\/shorts\/|youtube\.com\/embed\/)([A-Za-z0-9_-]{11})/,
    /^([A-Za-z0-9_-]{11})$/,
  ];
  for (const p of patterns) {
    const match = cleaned.match(p);
    if (match) return match[1];
  }
  return null;
}

export async function fetchYouTubeMetadata(videoUrl) {
  const videoId = extractYouTubeVideoId(videoUrl);
  if (!videoId) {
    return { valid: false, error: "Invalid YouTube URL or video ID." };
  }

  const canonicalUrl = `https://www.youtube.com/watch?v=${videoId}`;
  const oembedUrl = `https://www.youtube.com/oembed?url=${encodeURIComponent(canonicalUrl)}&format=json`;

  try {
    const resp = await fetch(oembedUrl, { signal: AbortSignal.timeout(8000) });
    if (!resp.ok) {
      return {
        valid: true,
        videoId,
        canonicalUrl,
        accessible: false,
        transcriptAvailable: false,
        error: `Could not access public video metadata (HTTP ${resp.status}). The video may be private, age-restricted, or unavailable.`,
      };
    }
    const data = await resp.json();
    return {
      valid: true,
      videoId,
      canonicalUrl,
      accessible: true,
      title: data.title || "",
      authorName: data.author_name || "",
      authorUrl: data.author_url || "",
      thumbnailUrl: data.thumbnail_url || `https://i.ytimg.com/vi/${videoId}/hqdefault.jpg`,
      transcriptAvailable: false,
      note: "Public oEmbed metadata retrieved. Full automatic transcript extraction requires YouTube Data API / user-provided transcript text.",
    };
  } catch (err) {
    return {
      valid: true,
      videoId,
      canonicalUrl,
      accessible: false,
      transcriptAvailable: false,
      error: `Failed to fetch video metadata: ${err.message}`,
    };
  }
}
