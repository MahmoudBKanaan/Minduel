import eslint from "@eslint/js";
import jsxA11y from "eslint-plugin-jsx-a11y";
import reactHooks from "eslint-plugin-react-hooks";
import reactRefresh from "eslint-plugin-react-refresh";
import tseslint from "typescript-eslint";

export default tseslint.config(
  {ignores: ["dist/**", "coverage/**", "src/api/generated/**"]},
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
