import {render, screen} from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import {Dialog, SideSheet} from "../components/Primitives";
import {RequireRole} from "../features/studio/RouteAccess";
import {StudioProvider, useStudio} from "../features/studio/StudioContext";

function LocaleControl() {
  const {setLocale} = useStudio();
  return (
    <button
      onClick={() => {
        setLocale("ar");
      }}
      type="button"
    >
      Arabic
    </button>
  );
}

describe("administration security and accessibility boundaries", () => {
  it("denies direct content access when the active role is not permitted", () => {
    render(
      <StudioProvider>
        <RequireRole roles={["CONTENT_EDITOR"]}>
          <p>restricted content</p>
        </RequireRole>
      </StudioProvider>,
    );

    expect(screen.getByRole("heading", {name: "You do not have access"})).toBeVisible();
    expect(screen.queryByText("restricted content")).not.toBeInTheDocument();
  });

  it("applies Arabic language and RTL direction before authentication", async () => {
    const user = userEvent.setup();
    render(
      <StudioProvider>
        <LocaleControl />
      </StudioProvider>,
    );

    await user.click(screen.getByRole("button", {name: "Arabic"}));
    expect(document.documentElement).toHaveAttribute("lang", "ar");
    expect(document.documentElement).toHaveAttribute("dir", "rtl");
  });

  it("labels dialogs and closes them with Escape", async () => {
    const user = userEvent.setup();
    const onClose = vi.fn();
    render(
      <Dialog onClose={onClose} onConfirm={vi.fn()} open title="Confirm suspension">
        Review the action.
      </Dialog>,
    );

    expect(screen.getByRole("dialog", {name: "Confirm suspension"})).toBeVisible();
    await user.keyboard("{Escape}");
    expect(onClose).toHaveBeenCalledOnce();
  });

  it("labels side sheets and closes them with Escape", async () => {
    const user = userEvent.setup();
    const onClose = vi.fn();
    render(
      <SideSheet onClose={onClose} open title="Case details">
        Restricted case information.
      </SideSheet>,
    );

    expect(screen.getByRole("dialog", {name: "Case details"})).toBeVisible();
    await user.keyboard("{Escape}");
    expect(onClose).toHaveBeenCalledOnce();
  });
});
