import {AuthoritativeResourcePage} from "../AuthoritativeResourcePage";
import {useAdminRepository} from "../adminRepository";

export function OperationsPage() {
  const repository = useAdminRepository();
  return (
    <AuthoritativeResourcePage
      description="Live dependency health, queue and media coordination, retention jobs, outbox state and release-evidence readiness."
      purpose="Local operational oversight"
      query={(purpose) => repository.operations(purpose)}
      queryKey={["operations", "status"]}
      title="Operations overview"
    />
  );
}
