import { Link } from 'react-router'
import { RoomListingPage } from '../pages/RoomListingPage'

export function BranchTableRow({ branch, reloadTableFunction }) {
    return (
        <tr className="link">
            <td>{ branch.name }<div className="hint"></div></td>
            <td>{ branch.address }</td>
            <td className="r strong">{ branch.city }, { branch.country }</td>
            <td className="muted">{ branch.timezone }</td>
            <td className="r">
            <div className="actions">
                <Link className="btn btn-sm" href={`/properties/${branch.id}/rooms`}>View rooms</a>
                <Link className="btn btn-ghost btn-sm icon-btn" href={`/properties/${branch.id}/edit`}>Add edit icon here</a>
            </div>
            </td>
        </tr>
    )
}