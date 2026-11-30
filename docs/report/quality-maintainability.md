Maintainability

1. Advantages
- Normalized database tables: Since non-key data is not duplicated across tables, it is simple to correct wrong values. As a result, corrections only need to be made for one table rather than several because they only retain references. For example, an error in the branch address can be corrected in the branch table, but since related tables like room_listings simply retain the branch reference ID, they can be unaltered.
- Frontend separation of concerns: Each module in a modularized components design is divided into layers with distinct functions, including components for view displaying, hooks for interaction event definitions and state management, and services for backend communication. Focusing on the layer responsible for the mistake makes troubleshooting easier. For example, when a property card is clicked, the property details are not displayed, indicating the hook layer specifying that clicking event is probably flawed.

2. Limitations
- 
- 