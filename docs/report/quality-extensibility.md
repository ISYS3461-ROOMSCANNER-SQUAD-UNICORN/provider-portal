# Quality: Extensibility

## Advantage

- Modular monolith architecture while splits the backend structure into multiple modules for each system entity, the internal structure remains similar, with layers including controller, service, repository, model, and DTO. Any new feature (e.g. add new property/branch) can follow that pattern in appropriate module (e.g. branch module).
- The data model is normalized, meaning any non-key field only appears once in 1 table, which applies also to any new fields in the future. For example, if a branch wants to declare it has a pool, a new field `poolAvailable` can be added to the `branch` table, other linked tables such as `booking` can access this new info through the branch ID and join operation without any changes, ensuring consistency through reference foreign keys.

## Limitations

**1. Percentage only discount**

- Relevant references:
    - Decisions: D07
    - ProviderPortalSRS: 2.8
    - Data model: s2-data
    
For this project, the team has determined that discount packages will only be based on percentages (e.g., 10% off). As a result, specific dollar amount discounts (e.g., $20 off) are not feasible at this time. To accommodate such discounts, it would be necessary to add a new column to the `discount_package`, create two calculation paths, and conduct additional testing. 
- This trade-off is acceptable since it is easier to implement, and SRS enables the team to establish the discount policy calculation, no need to complicate this feature.

**2. Database sharding by country**

- Relevant references:
    - Decisions: D27
    - ProviderPortalSRS: 2.6
    - Data model: s4-data

For database sharding, the team has decided on sharding by branch country which enables each shard to handle bookings for branches located in the US or Canada. However, this approach complicates the process of adding more countries. For instance, when expanding to Ecuador, the system would need a new booking database with a different ID prefix (e.g., EC), along with new routing configurations to connect to the main primary database and facilitate cross-country bookings. 
- This trade-off is acceptable for this project since the requirement is limited to just two countries.

Sources: [rationale](../entities-rationale.md); [decisions](../decisions.md); [S4 data model](s4-data.md).