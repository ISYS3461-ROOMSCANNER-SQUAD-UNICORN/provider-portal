Maintainability

1. Advantages
- Normalized database tables: Since non-key data is not duplicated across tables, it is simple to correct wrong values. As a result, corrections only need to be made for one table rather than several because they only retain references. For example, an error in the branch address can be corrected in the branch table, but since related tables like room_listings simply retain the branch reference ID, they can be unaltered.
- Frontend separation of concerns: Each module in a modularized components design is divided into layers with distinct functions, including components for view displaying, hooks for interaction event definitions and state management, and services for backend communication. Focusing on the layer responsible for the mistake makes troubleshooting easier. For example, when a property card is clicked, the property details are not displayed, indicating the hook layer specifying that clicking event is probably flawed.

2. Limitations
- Numerous fields: Certain tables contain a large number of attributes (e.g. booking table), which may require more time to comprehend each one, or troubleshoot issues due to the increased data volume of each record.
    - This is an accepted trade-off for business purposes, as keeping booking details within the same table allows booking records to be stored and retrieved together, making it easier to maintain a complete booking history. 
- Shared components dependency: Since multiple pages may use the same shared components, modifying one component may affect other pages that depend on it. This requires additional checking and testing to ensure that existing pages functions and displays correctly. For example, changing the size of a shared card component may cause cards to overlap on listing pages such as property list view.
    - This is an accepted trade-off for its reusability, reducing duplicated code, and consistent component update across all dependent pages.