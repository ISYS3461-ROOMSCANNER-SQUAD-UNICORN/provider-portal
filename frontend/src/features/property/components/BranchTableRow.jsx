import { Link } from 'react-router'
import { Pencil } from 'lucide-react'
import { Button } from './Button'

export function BranchTableRow({ branch, reloadTableFunction }) {
    return (
        <tr className="link">
            <td>{ branch.name }<div className="hint"></div></td>
            <td>{ branch.address }</td>
            <td>{ branch.city }, { branch.country }</td>
            <td>{ branch.timezone }</td>
            <td>
                <div className="flex items-center justify-start gap-2">
                    <Button as={Link} to={`/properties/${branch.id}/rooms`} variant="secondary">
                        Rooms
                    </Button>
                    <Link
                        to={`/properties/${branch.id}/edit`}
                        aria-label={`Edit ${branch.name}`}
                        className="inline-flex size-10 items-center justify-center rounded-[10px] text-[#235e55]! hover:bg-[#edf4f0]"
                    >
                        <Pencil className="size-4" aria-hidden="true" />
                    </Link>
                </div>
            </td>
        </tr>
    )
}