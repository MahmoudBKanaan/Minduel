import {createBrowserRouter, RouterProvider} from "react-router-dom";

const router = createBrowserRouter([
  {
    path: "/",
    element: (
      <main>
        <h1>Minduel Administration</h1>
        <p>Authorised staff access only.</p>
      </main>
    ),
  },
]);

export function Router() {
  return <RouterProvider router={router} />;
}
