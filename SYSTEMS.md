# ระบบทั้งหมด แยกตามแบรนด์ (Time SMP)

สองแบรนด์ใช้ฐานโค้ดเดียวกัน (`src/main/java/studio/timeandtime/claimmap`) ต่างกันที่ระบบที่ถอด/เพิ่ม — ตารางนี้คือที่เดียวที่ใช้ดูว่าแบรนด์ไหนมีอะไร ทุกแถวตรวจกับโค้ดจริงแล้ว

- **main** = `timesmp.jar` (รีลีส `latest`) — เซิร์ฟเวอร์ที่รันในเครื่องนี้
- **openworld** = `timesmp-openworld.jar` (รีลีส `openworld-latest`) — ไม่ได้ติดตั้งบนเครื่องนี้

| | main | openworld |
|---|---|---|
| ไฟล์ Java (`src/main`) | 176 | 144 |
| คำสั่งระดับบนสุด (top-level) | 29 | 23 |
| คำสั่งย่อยทั้งหมด (`literal` ไม่ซ้ำ) | 92 | 68 |
| ไฟล์ Mixin | 32 | 28 |
| ไฟล์เทสต์ | 75 | 60 |
| เทสต์ที่รันได้ (`@Test`) | 394 | 340 |
| config key (`ClaimMapConfig`) | 157 | 128 |

`✓` = มีในแบรนด์นั้น · `—` = ไม่มี

ตัวเลขทั้งหมดวัดสด ณ commit `287e5d4` ด้วยคำสั่งในหัวข้อ [วิธีวัดซ้ำ](#วิธีวัดซ้ำ) ถ้าตัวเลขในตารางไม่ตรงกับที่วัดได้ ให้ยึดผลจากคำสั่ง

## เศรษฐกิจ

| ระบบ | main | openworld | ที่ใช้ |
|---|:---:|:---:|---|
| เงิน/บัญชี + ล็อกอินด้วยรหัส (PBKDF2) | ✓ | ✓ | `/money` `/pay` `/auth` |
| ตลาดผู้เล่น (ตั้งขาย/ซื้อ) | ✓ | ✓ | `/ah` `/buy` |
| ประมูลโฉนดที่ดิน (`/ah cell`) | ✓ | — | `/claim at` |
| ล็อก 1 ชม. ก่อนยกเลิกประมูล/ตลาด | ✓ | ✓ | `marketCancelLockSeconds` |
| ออเดอร์ซื้อ/ขาย (order board) | ✓ | ✓ | `/order` |
| ร้านค้าเซิร์ฟเวอร์ / ราคากลาง | ✓ | ✓ | `/price` → GUI |
| คลังสินค้าเซิร์ฟเวอร์ | ✓ | ✓ | GUI จาก `/price` / `/buy` |
| กล่องจดหมาย (ไอเท็มคืนจากการยกเลิก) | ✓ | ✓ | `/mail` |
| รายงานรายได้/ค่าธรรมเนียมบนเว็บ | ✓ | ✓ | หน้าเว็บ `/economy` `/fees` + `/api/fees.csv` (ไม่ใช่คำสั่งในเกม) |

## ที่อยู่อาศัยและการเดินทาง

| ระบบ | main | openworld | ที่ใช้ |
|---|:---:|:---:|---|
| บ้าน 5 ช่อง (ช่องแรกฟรี) | ✓ | ✓ | `/sethome` `/home` `/delhome` |
| ราคาบ้านแยกตามมิติ (overworld/nether/end) | ✓ | ✓ | `HomeManager.costsFor` |
| วาร์ปหาผู้เล่น | ✓ | ✓ | `/tpa` `/tpaccept` `/tpdeny` `/tpacancel` |
| จุดตายครั้งล่าสุด | ✓ | — | `/sb deaths` (อันดับผู้ตายมากสุด) มีทั้งสองฝั่ง · `/d` (พิกัดจุดตายล่าสุด) มีเฉพาะ main |
| หลายโลก / หลายมิติ + ป้ายชื่อโลก | ✓ | ✓ | `/main` + `/lobby` (ลงทะเบียนตามชื่อโลกอัตโนมัติ) |
| จุดเกิดตอนตาย (เตียง → สุ่มในโลกหลัก → lobby) | ✓ | ✓ | `WorldSpawnProtection` (ทั้งสองแบรนด์) · openworld เพิ่ม `RespawnChoice` เป็นตัวตัดสินแบบ pure logic ที่ทดสอบแยกได้ |
| ผ่านประตู Nether/End ระหว่างต่อสู้ไม่ถือว่าหนีการต่อสู้ | — | ✓ | `mixin/CombatPortalEscapeMixin` + `CombatTagManager.exemptNextLevelChange` (openworld เท่านั้น) |
| เลือกโลกผ่าน GUI | ✓ | — | `/wo` |
| โลก `find` (โหลดโดย `setup.sh` จากรีลีส `findmap`) | ✓ | — | คำสั่ง `/find` สร้างตอนรันจากชื่อโลก (`WorldManager.registerWorldCommand`) ไม่ใช่ `literal` ในโค้ด |
| สนาม End (EndArena) | ✓ | — | `world/EndArenaManager` |

## ผู้เล่นและสังคม

| ระบบ | main | openworld | ที่ใช้ |
|---|:---:|:---:|---|
| อันดับ/ป้ายชื่อ/แท็บลิสต์ | ✓ | ✓ | `/sb` |
| เวลาเล่นและกิจกรรม | ✓ | ✓ | `/playtime` |
| สถิติ ขุด/วาง/คราฟต์/ตกปลา/ค้า | ✓ | ✓ | `/mined` `/placed` `/crafted` `/fish` `/traded` |
| สถิติการเดินทาง (เดิน/วิ่ง/ว่าย/เรือ/บิน/ขี่สัตว์) | ✓ | ✓ | `/sb travel` (เหมือน `/walked` `/walk` `/distance`) |
| สกิน | ✓ | ✓ | `/skin` |
| เมนูช่วยเหลือ | ✓ | ✓ | `/help` `/timesmp` |
| แจ้งเตือนแบบ dialog | ✓ | ✓ | `KickNotices` |
| กันบอท/กรองคำสั่ง | ✓ | ✓ | `CommandFilter` |

## เขตที่ดิน (เฉพาะ main)

| ระบบ | main | openworld | ที่ใช้ |
|---|:---:|:---:|---|
| เขต 500×500 ช่อง (จอง/ซื้อ) | ✓ | — | `/map` `/claim` |
| ดูว่าเรายืนช่องไหน | ✓ | — | `/here` |
| เพิ่ม/ลบสมาชิกในเขต | ✓ | — | `/claim add` `/claim remove` |
| โอนกรรมสิทธิ์ | ✓ | — | `/claim tf` |
| วาร์ปไปยังเขต | ✓ | — | `/claim tp` |
| นำโฉนดขึ้นประมูล | ✓ | — | `/claim at` |
| ราคาที่ดินตามทำเล | ✓ | — | `LandPriceService` |
| เปิด/ปิด PvP รายเขต | ✓ | — | `/pvp` |
| สิทธิ์สร้าง/ทำลายในเขต | ✓ | — | `Protection` |
| ล็อกม้า/พาหนะในเขต | ✓ | — | `ClaimRideGuard` `ClaimRidePolicy` |
| กันการบุกรุกเขต | ✓ | — | `claimintrusion/ClaimIntrusionPolicy` |
| ป้องกันฟาร์มในเขต | ✓ | — | `FarmProtectionPolicy` |
| ประกาศเจ้าของเขต | ✓ | — | `ZoneAnnouncer` |
| ประมูลโฉนด (`AuctionManager` อ้าง RegionManager) | ✓ | — | `/ah cell` |

## การต่อสู้

| ระบบ | main | openworld | ที่ใช้ |
|---|:---:|:---:|---|
| แท็กการต่อสู้ (กันหนีกลางไฟต์) | ✓ | ✓ | `CombatTagManager` |
| กฎการฆ่า/ของรางวัล | ✓ | ✓ | `CombatKillPolicy` |
| ดูเอลตัวต่อตัว | ✓ | — | `/duel` `/pl` (สนามอยู่ใน `find`) |
| พอร์ทัล Nether/End | ✓ | — | `PortalGate` `PortalRouting` `PortalReturn` |
| บังคับพอร์ทัล End ในโลกหลัก | ✓ | — | `mixin/EndPortalBlockMixin` |
| ล็อกพอร์ทัลตามโลก | ✓ | — | `mixin/PortalGateMixin` |

## ประสิทธิภาพ

| ระบบ | main | openworld | ที่ใช้ |
|---|:---:|:---:|---|
| รวม XP orb | ✓ | ✓ | `perf/ClumpOptimizer` |
| ลด view distance เมื่อ mspt สูง | ✓ | ✓ | `perf/DynamicDistanceManager` |
| เพดานซิลเวอร์ฟิชแบบไม่ฆ่า | ✓ | ✓ | `perf/SilverfishSoftCap` + `mixin/InfestedSpawnCapMixin` |
| ม็อดประสิทธิภาพฝังใน jar (13 ตัว) | ✓ | ✓ | [PERF_MODS.md](PERF_MODS.md) |

## ของตกพื้น

ปล่อยเป็นพฤติกรรม vanilla ล้วน ไม่มีตัวล้างของของม็อดแล้ว

| ระบบ | main | openworld | หมายเหตุ |
|---|:---:|:---:|---|
| ของตกพื้นหายเอง | ✓ | ✓ | vanilla despawn 5 นาที (`ItemEntity.age`) |
| ล้างของเป็นรอบ | ✗ | ✗ | ถอดออกแล้ว — ไม่มี `GroundItemCleaner` |
| ของที่หมด chunk หายตอนโหลดกลับ | ✗ | ✗ | ถอดออกแล้ว — ไม่มี `GroundItemVanisher` |
| ล้างของตอนปิดเซิร์ฟเวอร์ | ✗ | ✗ | ถอดออกแล้ว — ไม่มี `sweepOnShutdown` |

### สิ่งที่ถอดออกไป

คลาส `GroundItemCleaner` และ `GroundItemVanisher` ถูกลบทั้งไฟล์ รวมถึงจุดที่เรียกใช้ใน `ClaimMap` (field, `END_SERVER_TICK`, `SERVER_STOPPING`) และบรรทัดนับถอยหลังใน tab list ของ `TabListManager`

config ที่เลิกใช้จะถูกตัดออกจากไฟล์ของเจ้าของเซิร์ฟเวอร์อัตโนมัติตอน `load()`:

```
itemClearEnabled itemClearSeconds itemClearWarnings itemClearMessage
itemVanishOnReturn itemClearOnShutdown
```

### ยังเหลืออะไรที่แตะของอยู่

| ระบบ | คลาส | ขอบเขต |
|---|---|---|
| ของรางวัลดูเอล | `DuelManager.removeTaggedDrops` | ลบเฉพาะของที่ติด `timesmp_duel_drop` ในสนามดูเอลตอนจบแมตช์ |

นี่เป็นกติกาของโหมดดูเอล ไม่ใช่ระบบล้างของทั้งเซิร์ฟเวอร์ — ไม่แตะของของผู้เล่นนอกสนาม

### ผลที่ผู้เล่นจะเห็น

| สถานการณ์ | ผล |
|---|---|
| ของตกในที่ที่มีคนอยู่ | หายหลัง 5 นาที ตาม vanilla |
| ของตกแล้วคนออกไป | อยู่บนดิสก์จนกว่าจะมีคนโหลด chunk นั้นอีกครั้ง |
| กลับมาแล้วของยังอยู่ | ยังอยู่ — เก็บได้ตามปกติ |
| เซิร์ฟเวอร์ปิด | ของบนพื้นยังอยู่หลังเปิดใหม่ |

ข้อควรรู้: ของใน chunk ที่ไม่มีใครไปจะค้างบนดิสก์เรื่อย ๆ เพราะ vanilla ไม่มีกลไกลบของที่ไม่มีคนโหลด ถ้าต้องการคืนพื้นที่ต้องลบเองหรือใช้เครื่องมือภายนอก

## โลกและสภาพแวดล้อม

| ระบบ | main | openworld | ที่ใช้ |
|---|:---:|:---:|---|
| เวลาจริง / อากาศจริง | ✓ | ✓ | `world/RealWorldSync` |
| นาฬิกาโลก + งานตามเวลา | ✓ | ✓ | `/time` `world/GameClock` |
| สำรองโลกอัตโนมัติ | ✓ | ✓ | `world/WorldBackupManager` |
| สร้างโลกล่วงหน้า (pregen) | ✓ | — | main: `/pregen` `world/PregenManager` · openworld: ไม่มี engine ในม็อด — pregen เป็นของม็อด `twg` (`/twg pregen info`) และ branch `tsmp-pregen-twg` |
| รีสตาร์ทเซิร์ฟเวอร์ตามเวลา | ✓ | ✓ | `AutoRestartScheduler` |
| โหลด/ปลดโหลดโลกที่ไม่ได้ใช้ | ✓ | ✓ | `worldIdleUnloadSeconds` `WorldScanner` |
| กันโพรแทกต์พื้นที่ spawn | ✓ | ✓ | `WorldSpawnProtection` |
| ตกแต่ง lobby | ✓ | ✓ | `LobbyDecorationGuard` `LobbyDecorPolicy` |
| ระเบิดไม่ทำลายบล็อกใน lobby | ✓ | — | `mixin/ServerExplosionMixin` |
| กันเหยียบฟาร์มแลนด์ | ✓ | — | `mixin/FarmlandTrampleMixin` |

## Discord

| ระบบ | main | openworld | ที่ใช้ |
|---|:---:|:---:|---|
| บอท Discord (คำสั่ง/ประกาศ) | ✓ | — | `DiscordBridge` `DiscordGateway` `DiscordRest` |
| กระดานประมูล/ออเดอร์ลง Discord | ✓ | — | `AuctionBoardDiscord` `OrderBoardDiscord` |
| ผูกบัญชีเกมกับ Discord | ✓ | — | main: `discordPlayerLinks` ใน `ClaimMapConfig` |
| ป้ายแจ้งเตือนตอนถูกเตะ | ✓ | — | `KickNotices` `mixin/FlyingKickNoticeMixin` |

แบรนด์ openworld **ไม่มีระบบ Discord เลย** — การ์ดออเดอร์/ประมูลถูกบันทึกลง dashboard feed อย่างเดียว
(`OrderBoardFeed` `AuctionBoardFeed` → `status/BoardFeed`) คีย์ `discord*` ทุกตัวถูก retire ออกจาก
`timesmp.properties` และหน้าเว็บ `/integrations` เหลือแค่ส่วนตรวจ/อัปเดตม็อด

## หน้าเว็บสถานะ (read-only)

| ระบบ | main | openworld | ที่ใช้ |
|---|:---:|:---:|---|
| เว็บ `:8010` (ย้ายพอร์ตตอน reload ได้) | ✓ | ✓ | `status/StatusHttpServer` |
| เก็บสถิติย้อนหลัง + CSV | ✓ | ✓ | `StatusHistoryStore` `StatusCsv` |
| ตรวจอัปเดตม็อดผ่าน Modrinth | ✓ | ✓ | `ModrinthUpdater` |
| แสดงม็อดที่ฝังใน jar | ✓ | ✓ | `/integrations` |
| อัปเดต timesmp.jar จากหน้าเว็บ | ✓ | ✓ | `ModUpdateService` |
| บันทึกการกระทำ (audit) | ✓ | ✓ | `AuditLog` |
| วัดไฟ/CPU จากข้อมูลจริง | ✓ | ✓ | `EnergyMeter` `PowerModel` `HostMetrics` |

## การเข้าถึงเซิร์ฟเวอร์

| ระบบ | main | openworld | ที่ใช้ |
|---|:---:|:---:|---|
| คนที่ 11+ ถูกปฏิเสธ (`server_full`) | ✓ | — | ไม่มี `PlayerListFullRelayMixin` |
| คิวเมื่อคนเต็ม (ไม่เตะทิ้ง) | — | ✓ | `/queue` `LoginQueue` + `mixin/PlayerListFullRelayMixin` |
| นอนแล้วข้ามคืน (vanilla) | ✓ | — | ไม่มี mixin |
| นอนแล้วข้ามคืนไม่ได้ | — | ✓ | `mixin/SleepNoSkipMixin` |

## รูปภาพ/แผนที่ศิลปะ (เฉพาะ main)

| ระบบ | main | openworld | ที่ใช้ |
|---|:---:|:---:|---|
| แปลงรูปเป็นแผนที่ | ✓ | — | `/img` (`image/ImageStore` `MapArtConverter`) |

## ระบบที่ฝังในตัวม็อดแทนม็อดภายนอก (ทั้งสองแบรนด์)

| เดิม | แทนด้วย | เหตุผล |
|---|---|---|
| Clumps | `perf/ClumpOptimizer` | คุมรัศมี/ค่าเองได้ ไม่ต้องพึ่งม็อดนอก |
| `modo.zip` | `libs/perf/` 13 ม็อด | modo ส่งเวอร์ชันเก่ากว่าและซ้ำกับที่ฝังอยู่แล้ว |

ดูเวอร์ชันม็อดประสิทธิภาพทั้งหมดที่ [PERF_MODS.md](PERF_MODS.md)
คำสั่งทั้งหมดที่ผู้เล่นใช้ได้อยู่ที่ [COMMANDS.md](COMMANDS.md)

---

# ภาคผนวก: ความต่างเชิงโครงสร้างระหว่างสองแบรนด์

ส่วนที่เหลือของเอกสารนี้คือรายละเอียดว่าโค้ดสองแบรนด์ต่างกันตรงไหน มากแค่ไหน และอ้างคลาส/ไฟล์ไหน

## A. คำสั่งที่ต่างกัน

### ระดับบนสุด (29 vs 23)

**มีเฉพาะ main** (7):

| คำสั่ง | ทำอะไร |
|---|---|
| `claim` | ระบบเขตที่ดินทั้งหมด |
| `map` | แผนที่เขต 500×500 |
| `duel` | ดูเอลตัวต่อตัว (`duel/`) |
| `pl` | ย่อของ `duel` |
| `img` | แปลงรูปเป็นแผนที่ (`image/`) |
| `wo` | ตัวเลือกโลกผ่าน GUI (`world/WorldManager`) |
| `pregen` | สร้างโลกล่วงหน้า (`world/PregenManager`) — ถูกถอดออกจาก openworld แล้ว |

**มีเฉพาะ openworld** (1):

| คำสั่ง | ทำอะไร |
|---|---|
| `queue` | คิวเข้าคิวเมื่อคนเต็ม (`LoginQueue`) |

**ใช้ร่วมกัน 22 คำสั่ง** — `ah auth buy delhome eco help home mail main order pay price sb sell sethome skin timesmp tpa tpacancel tpaccept tpdeny twhite`

`wo` อยู่ใน main เท่านั้น — openworld ไม่มีตัวเลือกโลก แต่ยังมี `/main` `/lobby` จาก `world/WorldManager`

### literal ที่มีเฉพาะ main

ทั้งหมดมาจากกลุ่ม `/claim ...` ยกเว้น `map` ที่เป็นคำสั่งบนสุด — ยืนยันได้ว่าการถอดระบบที่ดินออกจาก openworld ถอดครบทุก subcommand ไม่ใช่แค่ซ่อน

```bash
for b in main timesmp-openworld; do
  for f in $(git grep -l 'dispatcher.register' $b -- src/main/java | sed "s|^$b:||"); do
    git show $b:$f | grep -oE 'register\(Commands\.literal\("[a-z0-9_-]+"' | sed 's/.*literal("//;s/"//'
  done | sort -u > /tmp/tops-$b.txt
done
comm -23 /tmp/tops-main.txt /tmp/tops-timesmp-openworld.txt   # main เฉพาะ
comm -13 /tmp/tops-main.txt /tmp/tops-timesmp-openworld.txt   # openworld เฉพาะ
```

## B. ไฟล์ Mixin ที่ต่างกัน (32 vs 28)

### มีเฉพาะ main (7 ไฟล์)

| ไฟล์ | ทำอะไร |
|---|---|
| `mixin/PortalGateMixin` | ล็อกพอร์ทัลตามโลก |
| `mixin/NetherPortalBlockMixin` | บังคับจุดหมายของประตู Nether |
| `mixin/NetherPortalBlockInvoker` | เปิด `NetherPortalBlock` ให้ mixin ข้างบนเรียกได้ |
| `mixin/EndPortalBlockMixin` | บังคับ End portal ในโลกหลัก |
| `mixin/ServerExplosionMixin` | ระเบิดไม่ทำลายบล็อกใน lobby |
| `mixin/FarmlandTrampleMixin` | กันเหยียบฟาร์มแลนด์ |
| `mixin/FlyingKickNoticeMixin` | แจ้งเตือนตอนผู้เล่นถูกเตะ (Discord) |

### มีเฉพาะ openworld (3 ไฟล์)

| ไฟล์ | ทำอะไร |
|---|---|
| `mixin/CombatPortalEscapeMixin` | ผ่านประตูระหว่างต่อสู้ไม่นับเป็นหนี |
| `mixin/PlayerListFullRelayMixin` | คนที่ 11+ เข้าคิวแทนการถูกปฏิเสธ |
| `mixin/SleepNoSkipMixin` | นอนแล้วไม่ข้ามคืน |

### ไฟล์ Mixin ที่มีทั้งสองฝั่ง

`InfestedSpawnCapMixin` และ mixin ชุดอื่น ๆ รวม 25 ไฟล์ — ใช้ร่วมกัน (32 − 7 = 25 ฝั่ง main, 28 − 3 = 25 ฝั่ง openworld)

## C. Config key ที่ต่างกัน (157 vs 128)

**มีเฉพาะ main** (7 + 26 คีย์ Discord):

| key | ระบบ |
|---|---|
| `cellSize` | ขนาดช่องเขตที่ดิน |
| `freeCellsPerPlayer` | ช่องฟรีต่อผู้เล่น |
| `maxCellsPerPlayer` | เพดานช่องต่อผู้เล่น |
| `claimRideGuard` | กันพาหนะในเขต |
| `claimRideGuardMessage` | ข้อความแจ้งพาหนะ |
| `claimRideSweepSeconds` | รอบตรวจพาหนะ |
| `zoneAnnouncements` | ประกาศเจ้าของเขต |

คีย์ Discord ทั้งหมด (26 key) มีเฉพาะ main — openworld retire ออกจาก `timesmp.properties` ตั้งแต่โหลด
(คีย์เดิมในไฟล์ของเจ้าของจะถูกลบอัตโนมัติ):

```
discordEnabled discordBotToken discordGuildId discordChatChannelId
discordOrderChannelId discordAuctionChannelId discordAnticheatChannelId
discordCommandChannelIds discordBridgeGameToDiscord discordBridgeDiscordToGame
discordMessageMaxLength discordQueueCapacity discordStatusOnWeb discordSkinEnabled
discordPlayerLinks discordSkinRoleIds discordSkinCooldownSeconds discordSkinMaxBytes
discordSkinAllowedHosts discordWebhookChat discordWebhookNamePrefix
discordRepostAsPlayer discordChatPrivateWhenOffline discordChatCleanupSeconds
discordOfflineHideRole discordImageChannelId
```

**มีเฉพาะ openworld** (4):

| key | ระบบ |
|---|---|
| `loginQueueEnabled` | เปิดคิว |
| `loginQueueMaxPlayers` | เพดานผู้เล่นก่อนเข้าคิว |
| `loginQueueNoticeSeconds` | รอบแจ้งเตือนในคิว |
| `loginQueueWaitMinutes` | เวลารอสูงสุด |

## D. ความต่างเชิงพฤติกรรมที่ไม่ได้อยู่ในโค้ด

| เรื่อง | main | openworld |
|---|---|---|
| ไฟล์ที่ปล่อย | `timesmp.jar` (รีลีส `latest`) | `timesmp-openworld.jar` (รีลีส `openworld-latest`) |
| CI | `Build` | `Build Open World` |
| โลก `find` | มี (โหลดโดย `setup.sh`) | ไม่มี |
| จุดตายล่าสุด | `/d` รายงานพิกัด + แจ้งพิกัดในแชตตอนตาย | ไม่มี `/d` และไม่แจ้งพิกัดตอนตาย |
| คนที่ 11+ | ถูกปฏิเสธ (`server_full`) | เข้าคิว |
| นอน | ข้ามคืนแบบ vanilla | ไม่ข้าม |
| pregen | `/pregen` ในม็อด | ม็อด `twg` เป็นเจ้าของ (`/twg pregen info`) |
| ติดตั้งบนเครื่องนี้ | ใช่ | **ห้าม** |

## E. กติกาการแก้โค้ดข้ามแบรนด์

1. เริ่มที่ `main` เสมอ ถ้าเป็นระบบที่มีทั้งสองฝั่ง
2. commit ฝั่งหนึ่งแล้ว `git cherry-pick` ไปอีกฝั่ง — เลือกฝั่งที่ conflict น้อยกว่า
3. `SYSTEMS.md` ต้องเหมือนกันทั้งสองแบรนด์ ตรวจด้วย:
   ```bash
   git diff --stat main timesmp-openworld -- SYSTEMS.md   # ต้องว่าง
   ```
4. ถ้าไฟล์มีเฉพาะ main อย่า cherry-pick ไฟล์นั้นไป openworld — จะได้คลาสที่อ้าง `RegionManager` ซึ่งไม่มีอยู่จริง
5. รันเทสต์ทั้งสองฝั่งก่อน push เสมอ:
   ```bash
   JAVA_HOME=/var/lib/tmos/tmsystem/work/.jdks/jdk-25.0.5.1+2 ./gradlew --offline cleanTest test build
   ```

## วิธีวัดซ้ำ

คำสั่งทั้งหมดในไฟล์นี้รันจากรากรีโป และไม่ต้องใช้เครือข่าย

```bash
# 1) ขนาด — ไฟล์, เทสต์, mixin, @Test
for b in main timesmp-openworld; do
  echo "$b java=$(git ls-tree -r --name-only $b | grep -c '^src/main/java/.*\.java$') \
testFiles=$(git ls-tree -r --name-only $b | grep -c '^src/test/java/.*\.java$') \
mixin=$(git ls-tree -r --name-only $b | grep -c 'src/main/java/.*/mixin/.*\.java$') \
tests=$(git grep -h -cE '@Test' $b -- 'src/test/java/**/*.java' | awk '{s+=$1} END {print s+0}')"
done

# 2) literal ทั้งหมด
for b in main timesmp-openworld; do
  echo "$b literals=$(git grep -hoE 'literal\("[a-z0-9_-]+"\)' $b -- 'src/main/java/**' | sed 's/literal("//;s/")//' | sort -u | wc -l)"
done

# 3) config key
for b in main timesmp-openworld; do
  echo "$b keys=$(git show $b:src/main/java/studio/timeandtime/claimmap/ClaimMapConfig.java \
    | grep -oE '^\s+public (boolean|int|long|String|double) [a-zA-Z0-9_]+' | awk '{print $NF}' | sort -u | wc -l)"
done
```

ภาพ ณ commit: main `c07ab66` · openworld `287e5d4`
