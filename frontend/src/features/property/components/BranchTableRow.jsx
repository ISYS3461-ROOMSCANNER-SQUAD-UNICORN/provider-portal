import { Link } from 'react-router'
import { Button } from './Button'

export function BranchTableRow({ branch, reloadTableFunction }) {
    return (
        <tr className="link">
            <td>{ branch.name }<div className="hint"></div></td>
            <td>{ branch.address }</td>
            <td>{ branch.city }, { branch.country }</td>
            <td>{ branch.timezone }</td>
            <td>
                <div>
                    <Button>
                        <Link to={`/properties/${branch.id}/rooms`}>View rooms</Link>
                    </Button>
                    <Link to={`/properties/${branch.id}/edit`}>Add edit icon here</Link>
                </div>
            </td>
        </tr>
    )
}