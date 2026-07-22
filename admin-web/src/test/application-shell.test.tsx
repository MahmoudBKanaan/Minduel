import {render, screen} from "@testing-library/react";
import {App} from "../app/App";

describe("application shell", () => {
  it("renders the administration landmark and access warning", async () => {
    render(<App />);
    expect(await screen.findByRole("heading", {name: "Minduel Administration"})).toBeVisible();
    expect(screen.getByText("Authorised staff access only.")).toBeVisible();
  });
});
