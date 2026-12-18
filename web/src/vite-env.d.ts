/// <reference types="vite/client" />

interface ImportMetaEnv {
  /** 管理台(kongming apps/admin)本地地址,构建期注入,缺省 localhost:5174。 */
  readonly VITE_KONGMING_ADMIN_URL?: string;
}

interface ImportMeta {
  readonly env: ImportMetaEnv;
}
