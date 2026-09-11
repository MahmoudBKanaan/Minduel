import eslint from "@eslint/js";
import jsxA11y from "eslint-plugin-jsx-a11y";
import reactHooks from "eslint-plugin-react-hooks";
import reactRefresh from "eslint-plugin-react-refresh";
import tseslint from "typescript-eslint";

export default tseslint.config(
  {
    ignores: [
      "dist/**",
      "coverage/**",
      "playwright-report/**",
      "test-results/**",
      "src/api/generated/**",
      "src/api/admin-generated/**",
    ],
  },
  eslint.configs.recommended,
  {
    languageOptions: {
      globals: {console: "readonly", document: "readonly", process: "readonly", window: "readonly"},
    },
  },
  {
    files: ["src/**/*.{ts,tsx}"],
    languageOptions: {parserOptions: {projectService: true, tsconfigRootDir: import.meta.dirname}},
    plugins: {"jsx-a11y": jsxA11y, "react-hooks": reactHooks, "react-refresh": reactRefresh},
    rules: {
      ...jsxA11y.flatConfigs.recommended.rules,
      ...reactHooks.configs.flat.recommended.rules,
      "react-refresh/only-export-components": ["error", {allowConstantExport: true}],
      "@typescript-eslint/no-floating-promises": "error",
      "@typescript-eslint/no-explicit-any": "error",
    },
  },
  ...tseslint.configs.strictTypeChecked.map((config) => ({
    ...config,
    files: ["src/**/*.{ts,tsx}"],
  })),
  ...tseslint.configs.stylisticTypeChecked.map((config) => ({
    ...config,
    files: ["src/**/*.{ts,tsx}"],
  })),

  {
    files: ["src/features/studio/**/*.{ts,tsx}", "src/components/**/*.{ts,tsx}"],
    rules: {
      "@typescript-eslint/no-floating-promises": "off",
      "@typescript-eslint/no-misused-promises": [
        "error",
        {checksVoidReturn: {arguments: false, attributes: false}},
      ],
      "@typescript-eslint/no-unnecessary-condition": "off",
      "@typescript-eslint/restrict-template-expressions": ["error", {allowNumber: true}],
      "jsx-a11y/label-has-associated-control": "off",
      "react-refresh/only-export-components": "off",
    },
  },
  {
    files: ["src/api/**/*.ts"],
    ignores: ["src/api/generated/**"],
    rules: {
      "no-restricted-syntax": [
        "error",
        {
          selector: "TSInterfaceDeclaration, TSTypeAliasDeclaration",
          message: "API transport models must be generated from OpenAPI under src/api/generated.",
        },
      ],
    },
  },
);
