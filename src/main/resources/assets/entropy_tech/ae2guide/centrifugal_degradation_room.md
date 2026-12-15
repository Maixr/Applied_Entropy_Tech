---
navigation:
  title: Centrifugal Degradation Room
  position: 135
categories:
- machines
item_ids:
- entropy_tech:centrifugal_degradation_room
---

# Centrifugal Degradation Room

Spins a **Meteor Ore** (`entropy_tech:meteor_<type>`) into the matching **raw ore**.

* 1 input slot, 14 output slots around it
* Consumes **1000 FE** (500 AE) per operation; 200,000 FE internal buffer
* Base time 100 ticks at PH 7; every +1 PH makes metals 1.5x faster and non-metals 1.5x slower
* PH = 7 + lg(k), k starts at 1 and is clamped to [1e-7, 1e7]; metals divide k by 10, non-metals multiply by 10
* Main output: 3 raw ore; 50% +3, 25% +3, 10% +5; 30% +3 of a same-family ore, 15% +3 more; 12.5% +1 Sky Dust
* 5 upgrade slots (speed / energy / redstone); side auto-output can be configured