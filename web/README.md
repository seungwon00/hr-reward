# React + TypeScript + Vite

## 환경변수

| 이름 | 설명 | 로컬 예시 |
| --- | --- | --- |
| `VITE_API_BASE_URL` | 백엔드 API 기본 주소. 개발 모드에서는 비워도 된다 | (비움) |

개발 모드(`npm run dev`)에서 `VITE_API_BASE_URL`이 비어 있으면 API를 같은 주소의 `/api`로 부르고,
Vite 개발 서버 프록시(`vite.config.ts`의 `server.proxy`)가 `http://localhost:8080`으로 넘긴다.
브라우저 입장에서는 같은 출처라 CORS 설정 없이 동작한다.

백엔드를 다른 주소로 직접 부르고 싶을 때만 `web/.env.development.local` 파일(Git 제외)에 적는다.

```
VITE_API_BASE_URL=http://localhost:8080
```

배포 빌드에서는 `VITE_API_BASE_URL`이 꼭 있어야 한다 (비어 있으면 요청 시 오류).

This template provides a minimal setup to get React working in Vite with HMR and some Oxlint rules.

Currently, two official plugins are available:

- [@vitejs/plugin-react](https://github.com/vitejs/vite-plugin-react/blob/main/packages/plugin-react) uses [Oxc](https://oxc.rs)
- [@vitejs/plugin-react-swc](https://github.com/vitejs/vite-plugin-react/blob/main/packages/plugin-react-swc) uses [SWC](https://swc.rs/)

## React Compiler

The React Compiler is not enabled on this template because of its impact on dev & build performances. To add it, see [this documentation](https://react.dev/learn/react-compiler/installation).

## Expanding the Oxlint configuration

If you are developing a production application, we recommend enabling type-aware lint rules by installing `tsrs` and editing `.oxlintrc.json`:

```json
{
  "$schema": "./node_modules/oxlint/configuration_schema.json",
  "plugins": ["react", "typescript", "oxc"],
  "options": {
    "typeAware": true
  },
  "rules": {
    "react/rules-of-hooks": "error",
    "react/only-export-components": ["warn", { "allowConstantExport": true }]
  }
}
```

See the [Oxlint rules documentation](https://oxc.rs/docs/guide/usage/linter/rules) for the full list of rules and categories.
