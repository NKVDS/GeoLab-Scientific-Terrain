# 0.3.5 浅水填积盆地回归见证修正

日期：2026-09-21。仅测试范围修正；没有改变生产生成、事件概率、物源预算或浅湖分类阈值。

## 原失败与边界

完整check26585退出1（17m3s），日志`build/full-check-035-integrated-ui-20260921-r1.log`。
唯一失败为`ScientificInfillTest`要求两类最终填积变体都有见证。种子19870423、有限Atlas Grid(-2,-2,5,5)、两profile合计6个盆地提案，但没有一个通过最终浅水条件；21个槽谷通过。

例如owner -2,1有2283湿柱，仅956浅柱，不满足半数浅水；owner 0,1有2971湿柱，仅1151浅柱。不能把沉积存在等同浅湖，也不能降低门槛或为了测试造浅湖。

## 独立调查

`tools/InfillQualificationProbe.java`的有限9×9审计退出0：cirque_lake有17盆/7合格浅湖，u_valley有7盆/1合格浅湖。日志`build/infill-qualification-probe-r1.log`。这个有限域结果本身不证明完整生产世界。

随后运行同工具`--production-witnesses`，使用完整生产Atlas和四个固定owner，退出0；日志`build/infill-production-witnesses-r1.log`。综合配置typical_landscape的owner3,0真实观测：

- 身份：`geolab:site/3/0/infill/basin`；种子19870423。
- 3029湿柱、2212浅柱、2883具有最终同源填积顶层的湿柱、2644厚度达标柱。
- 观测点(2431,214)，填积厚16.72771487708366，最终局部水深7.99640935360803。
- 通过既有最终地貌分类，不是改标签的结果。

此调查证明浅湖并未在这些生产样本中全部消失，不证明所有种子分布或客户端实际方块观感。

## 测试修正

保留原有限域的全部物源、线路、湖口、材料、指令和深水/干盆反例检查；始终追加上述固定综合配置生产见证。新见证同时检查最终同源顶层、原分类比例、实际采样水深、指令索引坐标、源/体积守恒和填积前后湖口高度不变。

中间版本曾采用扩大固定域条件搜索：88260通过44265检查，但已改成更严格的固定生产身份断言，不以“搜索直到通过”为最终测试。72401首轮因测试代码record访问方式错误未编译，已经修正。

最终固定生产版88055退出0，4m5s，44272检查，日志`build/scientific-infill-production-witness-r3.log`。旧完整check失败不能被此单项结果改写为成功。

## 候选归档（不是发布认证）

新构建`build/libs/geolab-0.3.5-playtest.1.jar`已通过只读归档/当前编译类逐字节验证：884448字节，419类、29 JSON；SHA-256 `D2275651198523C12798AD8D3D0E25D3B42B8BAD967914DDF84624FD617E3402`。

验证输出`build/candidate-035-playtest1-archive-r1.json`明确保留runtime_verified=false与release_approved=false。尚未同包运行和玩家部署；不能拿旧0.3.4运行证据认证这个包。
