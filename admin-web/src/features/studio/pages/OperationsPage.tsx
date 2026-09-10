import {AuthoritativeResourcePage} from "../AuthoritativeResourcePage";
import {useAdminRepository} from "../adminRepository";
export function OperationsPage() {
  const repository = useAdminRepository();
  return (
    <div className="operations-overview">
      <AuthoritativeResourcePage
        area="operations"
        title="Operations overview"
        description="Current dependency health, waiting participants, reservations, media rooms, background jobs and evidence."
        purpose="Local operational oversight"
        query={(purpose) => repository.operations(purpose)}
        queryKey={["operations", "status"]}
      />
    </div>
  );
}
