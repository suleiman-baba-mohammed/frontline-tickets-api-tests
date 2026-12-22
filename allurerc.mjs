// Allure report settings, read by `allure generate` locally and in the pipeline.
export default {
  name: "Frontline Tickets API tests",
  output: "./allure-report",
  plugins: {
    awesome: {
      options: {
        // One self-contained HTML file: it opens from disk and is easy to keep as a sample.
        singleFile: true,
        reportLanguage: "en",
        groupBy: ["epic", "feature", "story"],
      },
    },
  },
};
