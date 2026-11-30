// vite/client 타입은 tsconfig.app.json의 types로 포함된다
interface ImportMetaEnv {
  readonly VITE_API_BASE_URL?: string;
}

interface ImportMeta {
  readonly env: ImportMetaEnv;
}
