export default {
  build: { outDir: "../target/classes/static", emptyOutDir: true },
  server: { proxy: { "/api": "http://localhost:3000" } },
};
