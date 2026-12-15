---
navigation:
  title: 离心降解室
  position: 135
categories:
- machines
item_ids:
- entropy_tech:centrifugal_degradation_room
---

# 离心降解室

把**陨孕矿**（`entropy_tech:meteor_<种类>`）离心成对应的**粗矿**。

* 1 个输入槽，四周 14 个输出槽
* 每次消耗 **1000 FE**（500 AE）；内部缓存 200,000 FE
* PH=7 时基础 100 tick；PH 每 +1，金属快 1.5 倍、非金属慢 1.5 倍
* PH = 7 + lg(k)，k 初值 1、夹在 [1e-7, 1e7]；每处理金属 k/=10，非金属 k*=10
* 主产物 3 个粗矿；50% +3、25% +3、10% +5；30% 再加 3 个同色系、15% 再加 3 个；12.5% +1 陨石粉
* 5 个升级卡槽（加速 / 能源 / 红石）；可配置侧边自动弹出