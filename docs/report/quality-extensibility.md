Extensibility

1. Advantage
- Modular monolith architecture while splits the backend structure into multiple modules for each system entity, the internal structure remains similar, with layers including controller, service, repository, model, and DTO. Any new feature (e.g. add new property/branch) can follow that pattern in appropriate module (e.g. branch module).
- The data model is normalized, meaning any non-key field only appears once in 1 table, which applies also to any new fields in the future. For example, if a branch wants to declare it has a pool, a new field `poolAvailable` can be added to the `branch` table, other linked tables such as `booking` can access this new info through the branch ID reference and join operation without any changes.

2. Disadvantage
- 
- 