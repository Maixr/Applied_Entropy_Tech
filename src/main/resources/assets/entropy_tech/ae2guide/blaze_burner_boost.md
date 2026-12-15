---
navigation:
  title: Blaze Burner as Crafting Booster
  position: 140
categories:
- machines
item_ids:
- create:blaze_burner
---

# Blaze Burner as Crafting Booster

A Create **Blaze Burner** placed against the ME network (cable, machine or crafting CPU)
joins the network as a real AE device and **consumes 1 channel**.

It adds crafting storage and (when heated) co-processing parallelism to **every crafting CPU on that network**:

| State | Crafting storage | Parallel |
|---|---|---|
| Unlit | +256 B | - |
| Heated (fuel) | +1024 B | +2 |
| Superheated (blaze cake) | +4096 B | +4 |

* Multiple burners stack.
* Only active nodes count: if the network runs out of channels or the cable is removed, the bonus disappears.
* The burner keeps its normal Create heat-source behaviour.
* The bonus is applied on top of the CPU multiblock storage (1K block + burner = 1280 B).