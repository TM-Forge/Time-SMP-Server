# Time SMP Open World — ระบบคุ้มครอง 30 วินาที และรายการระบบทั้งหมด

> เอกสารนี้สรุป **ระบบคุ้มครอง 30 วินาที** (`WorldSpawnProtection`) และ **รายการระบบทั้งหมด** ของแบรนด์
> Open World (`timesmp-openworld.jar`) ณ สถานะปัจจุบัน
> ตารางเทียบสองแบรนด์แบบเต็ม (main vs openworld) อยู่ที่ [SYSTEMS.md](../SYSTEMS.md)

---

## 1. ระบบคุ้มครอง 30 วินาที (Spawn Protection)

คลาสหลัก: `src/main/java/studio/timeandtime/claimmap/WorldSpawnProtection.java`
(+ `mixin/ItemPickupProtectionMixin.java`, `RespawnChoice.java`)

### 1.1 ค่าคงที่

| ค่า | ค่า | ความหมาย |
|---|---|---|
| `PROTECTION_SECONDS` | `30` | ระยะเวลาคุ้มครอง (วินาทีจริง ตาม `System.currentTimeMillis()`, ไม่ใช่ tick) |
| `PROTECTION_BAR_SEGMENTS` | `10` | จำนวนช่องของหลอดบน action bar |
| `RANGE` | `1000` | รัศมีจุดเกิดสุ่ม = กรอบ ±1,000 บล็อก (2,000×2,000) รอบ origin |

### 1.2 ได้รับคุ้มครองเมื่อไหร่ (`grantProtection`)

| เหตุการณ์ | เส้นทาง |
|---|---|
| `/main` ครั้งแรก (ไม่เคยมีตำแหน่งบันทึก) | `WorldManager.executeTeleportToMainWorld()` → สุ่มจุด ±`RANGE` ใน overworld → `grantProtection` + ข้อความ "คุ้มครอง 30 วินาที" |
| `/main` (เคยมีตำแหน่งบันทึก) | กลับไป **โลกที่เคยอยู่ล่าสุด** (overworld / nether / end) ที่ **x y z เดิม** + `grantProtection` — ดูหัวข้อ 1.7 |
| เปลี่ยนมิติ/โลกออกจาก lobby ไปโลกอื่น | `AFTER_PLAYER_CHANGE_LEVEL` (leaving lobby) → `grantProtection` |
| ตายแล้วเกิดใหม่ที่เตียง | `AFTER_RESPAWN` (`RespawnChoice.Kind.BED`) → `grantProtection` |
| ตายแล้วไม่มีเตียง → สุ่มในโลกหลัก | `AFTER_RESPAWN` (`RANDOM_MAIN_WORLD`) → `randomSpawnPlayer()` → `grantProtection` |
| เข้าเซิร์ฟเวอร์ครั้งแรก (โหมดไม่มี lobby) | `JOIN` → `randomSpawnPlayer()` → `grantProtection` |
| เข้าเซิร์ฟเวอร์ซ้ำ (มีตำแหน่งเดิม) | `JOIN` / `AFTER_PLAYER_CHANGE_LEVEL` → `grantProtection` |
| วาร์ปเข้า managed world ที่ไม่ใช่ lobby (ถ้ามี — ปัจจุบัน openworld มีแค่ `lobby` ใน `worlds/`) | `WorldManager.executeTeleportLocked()` (path หลัง early-return ของ lobby) → `grantProtection` · **กรณี lobby: ไม่ให้ protection** (lobby กันดาเมจทุกอย่างอยู่แล้ว) |

**ไม่ได้รับ / ไม่ต่อเวลา:**
- อยู่ใน **lobby** → `grantProtection()` return ทันที (lobby กันดาเมจทุกอย่างอยู่แล้ว)
- ถ้ายังมี protection อยู่ (`isProtected(uuid) == true`) → return (ไม่รีเซ็ต/ไม่สะสมเวลา)
- protection เก็บใน memory (`protectedUntil` map) — รีสตาร์ทเซิร์ฟเวอร์หรือหลุดแล้วเข้าใหม่ = ไม่มีต่อ

### 1.3 ผลของคุ้มครอง

1. **กันดาเมจทุกประเภท**
   - `ServerLivingEntityEvents.ALLOW_DAMAGE` → ถ้า `isProtected(uuid)` และ `stillProtectedHere(...)` → คืน `false` (ยกเลิกดาเมจ)
   - `stillProtectedHere()` ปัจจุบันคืน `true` เสมอ (ไม่มีข้อยกเว้น claim แล้ว — ถอดระบบที่ดินออกจาก openworld)
2. **กันสภาพแวดล้อมราย tick (ไม่ใช้ potion effect)**
   - `applyProtectionGuard()` ทุก tick: `clearFire()` ถ้าติดไฟ, เติม `airSupply` ให้เต็ม (จำลอง fire resistance + water breathing)
   - ไม่มี HUD icon / particle ของ effect, กดนมวัว(HUD)ไม่หลุด — protection มาจาก damage gate อย่างเดียว
3. **ห้ามเก็บไอเท็ม**
   - `ItemPickupProtectionMixin` inject ที่ `ItemEntity.playerTouch` → cancel ถ้าผู้เล่น protected (กันดูดของระหว่างที่คนอื่นตีไม่ได้)
4. **การแสดงผล**
   - ตอนได้: action bar `§a[ระบบคุ้มครอง] คุณได้รับการคุ้มครองความปลอดภัย 30 วินาที` + เสียง `NotifySounds.alert`
   - ระหว่างนับถอยหลัง (อัปเดตเมื่อวินาทีเปลี่ยนเท่านั้น): `§a[ระบบคุ้มครอง] |§a|§8|... §fเหลืออีก §eN§f วินาที` — หลอด 10 ช่องหดตามเวลา
   - วินาทีที่ ≤ 5: เสียง `NotifySounds.teleportCountdown`
   - หมดเวลา: `§e[ระบบคุ้มครอง] หมดเวลาคุ้มครองความปลอดภัย 30 วินาทีแล้ว`
5. **หมดอายุอัตโนมัติ**
   - `tick()` (ทุก tick): เทียบเวลาจริง → ลบ state + แจ้ง action bar
   - ไม่มีการยกเลิกเมื่อผู้เล่นโจมตีคนอื่น (protection ยังอยู่จนครบ 30 วิ)

### 1.4 ยกเลิกก่อนกำหนด (`clearProtection`)

| เหตุการณ์ | ที่เรียก |
|---|---|
| เข้า lobby (join อยู่ lobby / เปลี่ยนมิติเข้า lobby) | `WorldSpawnProtection.register()` |
| เกิดใหม่เป็น lobby | `AFTER_RESPAWN` (lobby flow) |
| Combat log kill (ออกเกม/วาร์ปกลางไฟต์) | `CombatTagManager.performKill()` → `clearProtection(player)` ก่อนลงโทษ (กันคนติดแท็กใช้ protection กันโทษ) |
| วาร์ปเข้า lobby | `WorldManager.executeTeleportLocked()` |

- `clearProtection()` ลบ state + ลบ effect เก่า (`resistance`, `fire_resistance`, `water_breathing`) ที่อาจค้างจากเวอร์ชันก่อน
- **ไม่ชุบชีวิต**: ถ้าติด combat tag แล้วเปลี่ยนมิติ → `CombatTagManager.killIfTaggedEscape()` (ไม่ใช่ protection)

### 1.5 Lobby / กติกาเกี่ยวเนื่อง

- **lobby กันดาเมจทุกอย่าง** (`ALLOW_DAMAGE` → `false` ทุกครั้งเมื่ออยู่ใน lobby) และตั้ง gamemode `ADVENTURE` ให้ผู้ไม่ใช่แอดมิน
- **Void safety**: ทุก 5 tick ตรวจ lobby — ถ้า `Y < minY + 0.5` → teleport กลับ safe lobby spawn + `§e[Lobby] คุณตกนอกแมพ ระบบดึงกลับจุดเกิดให้แล้ว`
- **Lobby teleport แบบเลื่อน**: `scheduleLobbyTeleport()` รอ 5 ticks หลัง join/respawn (กันบั๊ก duplicate player entity + VMP map หลุด), `processPendingLobbyTeleports()` + `verifyLobbySpawn()` + `lobbyTeleportRetryUntil` (retry ทุก 20 ticks ถ้าล้มเหลว)
- **หลอดอาหาร (food bar)**: lobby ไม่เติมอาหารให้ (ลดตามปกติ) แต่ starvation ทำดาเมจไม่ได้เพราะ lobby กันดาเมจ
- **จุดเกิดสุ่ม**: `randomSpawnPlayer()` → `findSafeSpawnLocation(level, -RANGE, RANGE, -RANGE, RANGE)`:
  - `findRandomSafeLocation()` สุ่ม 40 ครั้ง: โหลด chunk แบบ `ChunkStatus.FULL` (เฉพาะอ่าน, ไม่ใช้ ticket), เอา surfaceY จาก heightmap `MOTION_BLOCKING`, ปฏิเสธ น้ำ/ลาวา/ไฟ/magma/cactus/seagrass/kelp, พื้นต้องเป็น solid, หา Y ที่เท้า+หัวเป็น air
  - ถ้าไม่เจอเลย → fallback ไป world respawn point (world spawn) พร้อมหาช่องว่าง
  - สำเร็จ → teleport + ข้อความ `§6[จุดเกิดสุ่ม] ...` + `grantProtection`
- **RespawnChoice** (pure logic, ทดสอบแยก): เตียง → `BED`, ไม่มีเตียง → `RANDOM_MAIN_WORLD`, ไม่มีโลกหลัก → `LOBBY`

### 1.6 ไฟล์ที่เกี่ยวข้อง

| ไฟล์ | หน้าที่ |
|---|---|
| `WorldSpawnProtection.java` | คุ้มครอง 30 วิ, สุ่มจุดเกิด, lobby teleport/verify, void safety |
| `mixin/ItemPickupProtectionMixin.java` | ห้ามเก็บไอเท็มระหว่างคุ้มครอง |
| `RespawnChoice.java` | ตัดสินจุดเกิด (BED / RANDOM_MAIN_WORLD / LOBBY) |
| `world/WorldManager.java` | `/main` (`executeTeleportToMainWorld`), `executeTeleportLocked`, `teleportToLobbySpawn` |
| `CombatTagManager.java` | `performKill()` clear protection ก่อนโทษ combat log |
| `NotifySounds.java`, `ActionBar.java` | เสียง/ข้อความ action bar |
| `src/test/java/.../RespawnChoiceTest.java` | เทสต์ logic จุดเกิด |

### 1.7 การจำตำแหน่งข้ามมิติ (`/main` กลับโลกล่าสุด)

`WorldManager.mainWorldPositions` (ไฟล์ `worlds/.main_world_positions.json`) เก็บ **โลกล่าสุดที่ผู้เล่นยืนอยู่ + x/y/z/yaw/pitch + dimension id** ไม่ใช่เฉพาะ overworld อีกต่อไป:

- **บันทึกเมื่อ**: disconnect (`recordPlayerCurrentWorldPosition`), ออกจากโลกไป lobby (`executeTeleportLocked` path lobby), server stop (`captureOnlineWorldPositions`), และก่อน `/main` เอง
- **บันทึกได้ทุกมิติ vanilla** (overworld / `minecraft:the_nether` / `minecraft:the_end`) — ที่เก่าบันทึกเฉพาะ overworld ทำให้ตำแหน่งในนรก/เอนด์หาย; managed world (`worlds/*`) ยังใช้ `.saved_positions.json` ของตัวเองตามเดิม
- **`/main` ทำอะไร**: อ่านตำแหน่งที่บันทึกไว้ → กลับไป **โลกนั้น** ที่พิกัดเดิม (ไม่บังคับ overworld) → Survival + protection 30 วิ + action bar บอกชื่อโลกและพิกัด
- **ตำแหน่งหาย/โลกถูกลบ** → fallback สุ่มจุดปลอดภัยใน overworld พร้อมข้อความ "โลกเดิมของคุณไม่มีแล้ว..."
- **อยู่ในโลกนั้นแล้ว** (เช่น logout ในนรก → เข้า lobby → `/main`) → ไม่เทเลพอร์ตซ้ำ แค่ข้อความ "คุณอยู่ในโลก ... อยู่แล้ว"
- **ตาย** → ล้างตำแหน่งทิ้งตามเดิม (`clearPlayerWorldPositionOnDeath`) — จุดเกิดใหม่ใช้เตียง/สุ่มตามส่วน 1.2
- ข้อมูลเก่า (ไม่มี field `dimension`) อ่านได้และถือเป็น `minecraft:overworld`
- ไม่มีใน lobby: การเข้า lobby จะบันทึกตำแหน่งก่อนเสมอ ดังนั้นออกจากนรกเข้า lobby แล้ว `/main` → กลับนรกที่พิกัดเดิม

---

## 2. รายการระบบทั้งหมดของ Open World (openworld)

### 2.1 ม็อดที่ติดตั้ง / โลก

| รายการ | รายละเอียด |
|---|---|
| `timesmp-openworld.jar` | ม็อดหลักแบรนด์ openworld (repo `Time-SMP-Server`) |
| `timesmp-pregen.jar` | pregen โลก (`/pregen start <radius>` — เจนตามมิติที่ยืน, เสร็จแล้ว **auto-chain โลกหลัก → นรก → เอนด์**), สแกน/ซ่อม chunk ค้างสถานะ, ตั้ง world border (บาเรียสีฟ้า) ที่ขอบ pregen ทุกมิติ, DH LOD pregen |
| `twg.jar` | Time WorldGen — worldgen แทน lithostitched+tectonic, contract lock + world pin (ข้ามให้ Flashback replay) |
| `fabric-api.jar` | Fabric API |
| โลก | `world` (main overworld, survival) + `worlds/lobby` (lobby, THE_VOID, มิติ `timeandtime:lobby`) |
| config | `world/world.json` = `{gamemode survival, random_spawn true, random_spawn_radius 1000}` (ค่า radius ที่ código จริงใช้คือ `WorldSpawnProtection.RANGE = 1000`) |

### 2.2 เศรษฐกิจ

| ระบบ | ที่ใช้ |
|---|---|
| เงิน/บัญชี + ล็อกอินด้วยรหัส (PBKDF2) | `/money` `/pay` `/auth` |
| ตลาดผู้เล่น (ตั้งขาย/ซื้อ) | `/ah` `/buy` |
| ล็อก 1 ชม. ก่อนยกเลิกประมูล/ตลาด | `marketCancelLockSeconds` |
| ออเดอร์ซื้อ/ขาย (order board) | `/order` |
| ร้านค้าเซิร์ฟเวอร์ / ราคากลาง | `/price` → GUI |
| คลังสินค้าเซิร์ฟเวอร์ | GUI จาก `/price` / `/buy` |
| กล่องจดหมาย (คืนไอเท็มจากการยกเลิก) | `/mail` |
| รายงานรายได้/ค่าธรรมเนียมบนเว็บ | `/economy` `/fees` `/api/fees.csv` |

### 2.3 ที่อยู่อาศัยและการเดินทาง

| ระบบ | ที่ใช้ |
|---|---|
| บ้าน 5 ช่อง (ช่องแรกฟรี) | `/sethome` `/home` `/delhome` |
| ราคาบ้านแยกตามมิติ | `HomeManager.costsFor` |
| วาร์ปหาผู้เล่น | `/tpa` `/tpaccept` `/tpdeny` `/tpacancel` |
| หลายโลก / หลายมิติ + ป้ายชื่อโลก | `/main` `/lobby` |
| จุดเกิดตอนตาย (เตียง → สุ่มโลกหลัก ±1000 → lobby) | `WorldSpawnProtection` + `RespawnChoice` |
| กันหนีไฟต์ผ่านพอร์ทัล | `CombatPortalEscapeMixin` + `CombatTagManager.exemptNextLevelChange` |
| คุ้มครอง 30 วินาทีหลังเกิด/เข้าโลก | `WorldSpawnProtection` (ดูส่วนที่ 1) |

### 2.4 ผู้เล่นและสังคม

| ระบบ | ที่ใช้ |
|---|---|
| อันดับ/ป้ายชื่อ/แท็บลิสต์ | `/sb` |
| เวลาเล่นและกิจกรรม | `/playtime` |
| สถิติ ขุด/วาง/คราฟต์/ตกปลา/ค้า | `/mined` `/placed` `/crafted` `/fish` `/traded` |
| สถิติการเดินทาง (เดิน/วิ่ง/ว่าย/เรือ/บิน/ขี่สัตว์) | `/sb travel` |
| สกิน | `/skin` |
| เมนูช่วยเหลือ | `/help` `/timesmp` |
| แจ้งเตือนแบบ dialog | `KickNotices` |
| กันบอท/กรองคำสั่ง | `CommandFilter` |

### 2.5 การต่อสู้

| ระบบ | ที่ใช้ |
|---|---|
| แท็กการต่อสู้ (กันหนีกลางไฟต์) | `CombatTagManager` |
| กฎการฆ่า/ของรางวัล | `CombatKillPolicy` |

### 2.6 ประสิทธิภาพ

| ระบบ | ที่ใช้ |
|---|---|
| รวม XP orb | `perf/ClumpOptimizer` |
| ลด view distance เมื่อ mspt สูง | `perf/DynamicDistanceManager` |
| เพดานซิลเวอร์ฟิชแบบไม่ฆ่า | `perf/SilverfishSoftCap` + `mixin/InfestedSpawnCapMixin` |
| ม็อดประสิทธิภาพฝังใน jar (13 ตัว) | [PERF_MODS.md](../PERF_MODS.md) |

### 2.7 ของตกพื้น

| ระบบ | หมายเหตุ |
|---|---|
| ของตกพื้นหายเอง | vanilla despawn 5 นาที (ไม่มีระบบล้างของในม็อด) |

### 2.8 โลกและสภาพแวดล้อม

| ระบบ | ที่ใช้ |
|---|---|
| เวลาจริง / อากาศจริง | `world/RealWorldSync` |
| นาฬิกาโลก + งานตามเวลา | `/time` `world/GameClock` |
| สำรองโลกอัตโนมัติ | `world/WorldBackupManager` — zip ตอนปิดเซิร์ฟเวอร์ (ข้ามถ้าเป็น auto-restart) + รายงาน **% ความคืบหน้า/ความเร็ว/ETA ทุก 5%** ลง console (`[backup] 42% — 5.7 GB / 13.5 GB — ... — ETA 01:38`) |
| รีสตาร์ทเซิร์ฟเวอร์ตามเวลา | `AutoRestartScheduler` |
| โหลด/ปลดโหลดโลกที่ไม่ได้ใช้ | `worldIdleUnloadSeconds` `WorldScanner` |
| กันโพรแทกต์พื้นที่ spawn | `WorldSpawnProtection` |
| ตกแต่ง lobby | `LobbyDecorationGuard` `LobbyDecorPolicy` |
| pregen โลก + world border | `timesmp-pregen` (`/pregen start <radius>` — เลือกโลกเองตามมิติที่สั่ง; เสร็จแล้ว chain อัตโนมัติ **overworld → the_nether (รัศมี R/8 − 16 บล็อก) → the_end (เท่าโลกหลัก)** ปิดด้วย `autoChain=false` ใน `pregen-settings.properties`; `worldBorderOnPregen` ตั้ง border ที่ขอบ pregen ทุกมิติ) |
| กันโหลดชังก์นอก world border | `mixin/PlayerTicketBorderMixin` (+ `ChunkMapLevelAccessor` `ChunkMapDistanceManagerAccessor`) ใน `timesmp.jar` — ยกเลิก player ticket เมื่อชังก์อยู่นอก border ของมิตินั้น (ผู้เล่นเดินชิดขอบจะเห็นกำแพง+void ไม่โหลดชังก์นอก; ทุกมิติที่มี border, มิติที่ยังเป็น border 60M แบบ vanilla ไม่กระทบ; ปิดชั่วคราวด้วย `-Dtimesmp.loadOutsideBorder=true`) |
| Time WorldGen (contract lock + world pin) | `twg` |

### 2.9 หน้าเว็บสถานะ (read-only, `:8010`)

| ระบบ | ที่ใช้ |
|---|---|
| เว็บ `:8010` (ย้ายพอร์ตตอน reload ได้) | `status/StatusHttpServer` |
| เก็บสถิติย้อนหลัง + CSV | `StatusHistoryStore` `StatusCsv` |
| ตรวจอัปเดตม็อดผ่าน Modrinth | `ModrinthUpdater` |
| แสดงม็อดที่ฝังใน jar | `/integrations` |
| อัปเดต timesmp.jar จากหน้าเว็บ | `ModUpdateService` |
| บันทึกการกระทำ (audit) | `AuditLog` |
| วัดไฟ/CPU จากข้อมูลจริง | `EnergyMeter` `PowerModel` `HostMetrics` |

### 2.10 การเข้าถึงเซิร์ฟเวอร์

| ระบบ | ที่ใช้ |
|---|---|
| คิวเมื่อคนเต็ม (ไม่เตะทิ้ง) | `/queue` `LoginQueue` + `mixin/PlayerListFullRelayMixin` |
| นอนแล้วข้ามคืนไม่ได้ | `mixin/SleepNoSkipMixin` |
| ล็อบบี้เป็นโลกเข้าเกม (Adventure) | `WorldManager` `WorldSpawnProtection` |

### 2.11 สิ่งที่มีเฉพาะแบรนด์ main (ไม่มีใน openworld)

- ระบบที่ดินทั้งหมด: `/claim`, `/map`, `/here`, `/claim add/remove/tf/tp/at`, `/pvp`, `LandPriceService`, `Protection`, `ClaimRideGuard`, `ClaimIntrusionPolicy`, `FarmProtectionPolicy`, `ZoneAnnouncer`, ประมูลโฉนด `/ah cell`
- ดูเอล: `/duel` `/pl`, โลก `find`, สนาม End (`EndArenaManager`), `/wo` (เลือกโลกผ่าน GUI)
- พอร์ทัล Nether/End: `PortalGate` `PortalRouting` `PortalReturn`, mixin พอร์ทัล / `ServerExplosionMixin`, `FarmlandTrampleMixin`
- `/d` (พิกัดจุดตายล่าสุด), `/pregen` ในม็อด (openworld ใช้ม็อด `timesmp-pregen` แยก), `/img` (แปลงรูปเป็นแผนที่)
- Discord ทั้งชุด (บอท, กระดานประมูล/ออเดอร์, ผูกบัญชี, แจ้งเตือนถูกเตะ)
- คนที่ 11+ ถูกปฏิเสธ (openworld ใช้คิว), นอนข้ามคืน vanilla (openworld ไม่ข้าม)
- คีย์ config / mixin / คำสั่งที่ต่างกันดูใน [SYSTEMS.md](../SYSTEMS.md) ภาคผนวก

---

## วิธีตรวจสอบซ้ำ

```bash
# ค่าคุ้มครอง/จุดเกิดสุ่ม
grep -n "PROTECTION_SECONDS\|RANGE =" src/main/java/studio/timeandtime/claimmap/WorldSpawnProtection.java

# เทสต์ logic จุดเกิด
JAVA_HOME=/path/to/jdk-25 ./gradlew --offline test --tests "studio.timeandtime.claimmap.RespawnChoiceTest"

# รายการระบบเต็ม (ตาราง main vs openworld)
less SYSTEMS.md
```

อ้างอิง: [SYSTEMS.md](../SYSTEMS.md) · [docs/OPENWORLD.md](OPENWORLD.md) · [docs/OPENWORLD_OWNER.md](OPENWORLD_OWNER.md) · [docs/OPENWORLD_PLAYER.md](OPENWORLD_PLAYER.md)
