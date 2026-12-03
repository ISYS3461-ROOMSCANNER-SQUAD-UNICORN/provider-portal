# Scalability

Scalability means handling growing demand by adding resources. These are expected benefits and limits of our proposed design, not measured capacity claims (M1-P03).

## Two advantages

**1. Booking data is split by branch country (D27, A03, BE-M07).** Each country database owns its `price_quote`, `booking`, `return_payout` and `outgoing_message` rows. When USA and Canada receptionists request their country-specific booking lists at the same time, Booking Repository queries the respective databases, so those reads can run in parallel over separate datasets. The `US-`/`CA-` ID prefix routes a booking lookup directly to its country store (E09). This distributes booking storage and query work instead of making both countries share one booking database.

**2. Stateless backend copies can share request load (R8, S04).** When more customers request quotes, Render's router can distribute requests across the two backend instances. Both use the same PostgreSQL stores and Redis login data, so a request does not depend on login state held by one instance. Adding instances can increase application processing capacity while the shared stores have spare capacity. Because PP is a modular monolith, this expands the whole backend, including its Booking module.

## Two limitations

**1. Country shards can grow unevenly (D27, A03).** When USA bookings grow much faster than Canadian bookings, the USA database handles most writes; spare Canada capacity cannot process those USA rows under the current routing rule. We accept two stable country keys because routing is simple. Initially we could give the busy database more resources. Later, splitting that country further would require data migration and changes to Booking Shard Router and the ID-routing scheme.

**2. Main database remains a shared capacity limit (A03, rationale §2).** When room searches and quote requests grow together, Property still reads `room_listing` and `branch` from the same Main database, even with more backend copies. Its CPU, I/O or connection capacity can therefore limit growth. One store keeps shared property data simpler to manage at this scale. We would first tune queries and indexes; later, a read replica could serve reads that tolerate delayed updates, while writes and freshness-sensitive checks stay on the primary.

Sources: [decisions](../decisions.md) D27; [entity architecture](../entities-architecture.md) E09/A03; [rationale](../entities-rationale.md) §§1–2; [stretch goals](../stretch-goals.md) S04. Render routing follows the [#92 hosting update](https://github.com/ISYS3461-ROOMSCANNER-SQUAD-UNICORN/provider-portal/pull/92), currently a draft dependency.
