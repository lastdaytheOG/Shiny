export default {
  fetch: () => new Response(null, {
    status: 301,
    headers: { Location: "https://shinymusic.in/", "Cache-Control": "public, max-age=3600" },
  }),
};
