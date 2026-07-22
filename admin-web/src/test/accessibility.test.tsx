import {render} from "@testing-library/react";
import {axe} from "vitest-axe";
import {App} from "../app/App";

it("has no automated accessibility violations in the application shell", async () => {
  const {container} = render(<App />);
  const results = await axe(container);
  expect(results.violations).toEqual([]);
});
