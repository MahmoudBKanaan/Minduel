import {render, screen} from "@testing-library/react";
import {App} from "../app/App";

describe("application shell", () => {
  it("renders the authoritative administrator authentication boundary", async () => {
    render(<App />);
    expect(
      await screen.findByRole("heading", {name: "Secure administration access"}),
    ).toBeVisible();
    expect(screen.getByText("Authoritative local administrator service")).toBeVisible();
  });
});
