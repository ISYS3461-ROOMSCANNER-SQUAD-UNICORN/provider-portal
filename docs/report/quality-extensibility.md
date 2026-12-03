# Quality: Extensibility

## Advantages

**1. Same backend module internal structure**

- Relevant references:
    - Architecture: A04, A05
    - CommonRequirements: BE-M01

Modular monolith architecture splits the backend structure into multiple modules for each system feature group, the internal structure remains similar, with layers including controller, service, repository, model, and DTOs. When a new feature group is introduced, it is established as a new module with its own internal package following the *same* structure, and the Modulith test (A05) fails the build if another module reaches its internal package (non-public).

**2. Normalized data model - main database**

- Relevant references:
    - Decisions: D09
    - Data model: ER diagram
    - Rationale: 4.10

The main database's data model is normalized, indicating that any of its non-key attribute is represented only once in a single table, which will also hold true for any future values. For example, when adding a new amenity (e.g. `DISH_WASHER`), it only requires adding a new entry in the `amenity` table and a new amenity code in the API contract. 

## Limitations

**1. Percentage only discount**

- Relevant references:
    - Decisions: D07
    - ProviderPortalSRS: 2.8
    - Data model: s2-data
    - API contract: BOOK-00
    
For this project, the team has determined that discount packages will only be based on percentages (e.g., 10% off). As a result, specific dollar amount discounts (e.g., $20 off) are not feasible at this time. To accommodate such discounts, it would be necessary to add a new column to the `discount_package`, change values in `price_quote` table (`discount_percent`, `discount_amount`), update API contract for quoting, create two calculation paths, and conduct additional testing. 
- This trade-off is acceptable since it is easier to implement, and SRS lets the team choose the discount rule, so there is no need to complicate this feature.

**2. Database sharding by country**

- Relevant references:
    - Decisions: D27
    - ProviderPortalSRS: 2.6
    - Data model: s4-data
    - Architecture: E09
    - Rationale: 2

For database sharding, the team has decided on sharding by branch country which enables each shard to handle bookings for branches located in the US or Canada. However, this approach complicates the process of adding more countries. For instance, when expanding to Mexico, the system would need a new booking database, a new ID prefix (e.g., MX) for entries in the new shard, and lists that span countries (a customer's bookings, providers with branches in several countries) must ask three databases and merge. 
- This trade-off is acceptable for this project since the requirement is limited to just two countries.

Sources: [rationale](../entities-rationale.md); [architecture](../entities-architecture.md); [decisions](../decisions.md); [S2 data model](s2-data.md); [S4 data model](s4-data.md).