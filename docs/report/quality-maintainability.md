# Quality: Maintainability

## Advantages


**1. Normalized database tables in main database** 

- Relevant references:
    - Architecture: ER diagram
    - Data model: s2-data
    - Rationale: R4, 3

Since non-key data is not duplicated across tables, it is simple to correct wrong values. As a result, corrections only need to be made for one table rather than several because they only retain references. For example, when a branch address error is discovered, it can be corrected in the `branch` table, but since related tables in the main database like `room_listing` simply retain the branch reference ID, they can be unaltered. However, this does not apply to tables outside of the main database like `booking` that stores values such as `branch_address`, `branch_name` and `room_name` as a snapshot instead of just a reference ID by design.

**2. Frontend separation of concerns.**

- Relevant references:
    - Architecture: Frontend component diagram 
    - CommonRequirements: FE-L01, FE-L02, FE-L03, FE-L04, FE-L05

Each module in a modularized components design is divided into layers with distinct functions, including components for view displaying, hooks for interaction event definitions and state management, and services for backend communication. Focusing on the layer responsible for the mistake makes troubleshooting easier. For example, when a PropertyCard is clicked, the property details are not displayed, indicating a possible fault in usePropertyDetail (hooks/).

## Limitations
**1. Archived table inconsistent values.** 

- Relevant references:
    - ProviderPortalSRS: PP-ROOM-S04
    - Rationale: 4.11
    - Decisions: D09

In the `archived_room_listing` table, certain fields that are stored in separate tables due to many-to-many relationships (e.g., `room_amenity` and `amenity`) are converted into JSON lists when archived to preserve record integrity. As a result, future modifications to these fields may not be reflected in archived records. For example, when an amenity entry is removed in `amenity` table, the `archived_room_listing` table still keeps its code, potentially causing confusion for future reviewers.
    - Despite the potential inconsistency, this also serves the purpose of an archive by preserving historical values as they were originally recorded. To avoid confusion, any changes to the `amenity` table should be properly documented.

**2. Shared components dependency**

- Relevant references:
    - Architecture: components/common
    - CommonRequirements: FE-M01

Since multiple pages may use the same shared components, modifying one component may affect other pages that depend on it. This requires additional checking and testing to ensure that existing pages work and display correctly. For example, changing the size of a shared card component may cause cards to overlap on listing pages such as property list view.
    - This is an accepted trade-off for its reusability, reducing duplicated code, and consistent component update across all dependent pages.

Sources: [rationale](../entities-rationale.md); [ER diagram](../diagrams/entities-erd.drawio.png), [decisions](../decisions.md); [S2 data model](s2-data.md).