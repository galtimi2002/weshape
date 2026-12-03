# A rajzból számolt értékek – hogyan számolunk

Munkapéldány a végén elkészülő rövid PDF-hez (Gál Timea, 2026-11-30). Csak azok a számítások
vannak benne, amelyek a felmérés 3D-s rajzából (az épület, a lakás, a tető, az ablakok,
az erkélyek és a környék) jönnek. Minden olyan szám, amely a mi becslésünk, [Becslés]
jelölést kap: ezeket mérnöknek kell jóváhagynia.

## 1. A tető síkjai (napelem a tetőn)

Kód: `calc/RoofPlanes.java`, felhasználja: `report/RooftopSolar.java`.

**Bemenet:** az épület körvonala a térképről (vagy ahogy a felhasználó kijavította), a tető
alakja (nyereg, kontyolt, lapos), a dőlése (alacsony 15°, közepes 35°, meredek 45°;
ha nincs megadva, 35°), és ami a tetőn áll (kémény, tetőablak, manzárd, egyéb, a helyével).

**Lépések:**
1. A körvonalat méterre váltjuk át a sarkai közepe körül (1° szélesség = 111 195 m,
   a hosszúságot a szélesség koszinuszával szorozva).
2. Az alapterület a körvonal területe.
3. A gerinc a körvonal köré írható legkisebb téglalap hosszabbik oldalával párhuzamos.
4. A síkok:
   - nyeregtető: két fél, mindkettő az alapterület fele, a gerinc két oldala felé néz;
   - kontyolt tető (egyforma dőléssel): a két végén egy-egy háromszög, mindegyik
     W²/4 (W a téglalap rövidebb oldala), a két hosszú oldalon a maradék fele-fele;
     a körvonal területére arányosítva;
   - lapos tető: egyetlen sík, nem néz semerre.
5. Egy sík valódi (ferde) területe = a rá eső alapterület ÷ cos(dőlés).
   Példa: 10 × 6 m-es ház, 35°-os nyeregtető: 2 × 30 ÷ cos 35° = 2 × 36,6 m².
6. Ami a tetőn áll, abból a síkból vonjuk le, amelyiken áll, a körülötte szabadon hagyott
   hellyel: kémény 2 m², a többi (szélesség + 0,6 m) × (mélység + 0,6 m) – tetőablak
   1,0 × 0,8 m → 2,24 m², manzárd 1,5 × 1,5 m → 4,41 m², egyéb 0,8 × 0,5 m → 1,54 m².
7. A sík égtája: délhez képest 22,5°-on belül dél, 67,5°-ig délkelet/délnyugat, 112,5°-ig
   kelet/nyugat, 157,5°-ig északkelet/északnyugat, azon túl észak.
8. Az azonos égtájra néző síkok egy csoport (kelet–nyugati nyeregtetőn a két fél együtt).
   Azt a csoportot választjuk, amelyik egy évben a legtöbbet termel: terület × az égtáj
   tényezője (dél 100%, DK/DNy 90–97%, K/Ny 75–85%, ÉK/ÉNy 55–65%, É 40–55%, lapos 85–88%).
9. Ha a felhasználó m²-ben megadta a tető méretét, a síkokat arra a méretre arányosítjuk.
10. A „ezt a részt szabadon hagynám” lépés továbbra is érvényes; a kéményt onnan nem vonjuk
    le még egyszer, ha a rajzon már rajta van.

**Nem a rajzból:** tömbház (ott nincs saját tető) és régi felmérés esetén a régi gombok
(kicsi 30, közepes 60, nagy 100 m²) és a kézzel megadott irány.

**Egyszerűsítés:** L alakú háznál a teljes alaprajzot egy tető fedi.

## 2. A lakás helyzete a tömbházban (fűtés)

Kód: `calc/FlatPosition.java`, felhasználja: `report/Baseline.java`.

**A gond:** a fűtési osztályok (kWh/m² évente, az építés kora szerint) családi házakon
mért értékek. Egy lakásnak kevesebb felülete ér kifelé, mellette, fölötte, alatta fűtött
lakások vannak.

**Egy ház hővesztesége, hová megy** [Becslés, a szakértő ablak-arányával]:

| Hová | Arány |
|---|---|
| szellőzés (friss levegő, résein át) | 20% [Becslés] |
| ablakok | a többi 32,5%-a = 26% [S6] |
| falak | a maradék 55%-a ≈ 29,7% [Becslés] |
| tető | a maradék 27%-a ≈ 14,6% [Becslés] |
| padló | a maradék 18%-a ≈ 9,7% [Becslés] |

**Ebből a lakásnál ennyi marad:**
- szellőzés: mind;
- falak: a külső falak hossza a ház négy falához (2 × (A + B)) képest; sima lakásnak egy
  külső fala van (A), saroklakásnak kettő (A + B);
- ablakok: a berajzolt ablakok összterülete ÷ (A × B), egy ház szokásos 15%-ához
  [Becslés: általában 12–20%] mérve, legfeljebb kétszerese; ha nincs berajzolt ablak,
  a ház szokásos aránya;
- tető: csak a legfelső emeleten;
- padló: csak a földszinten.

**Határok:** soha nem kevesebb a ház 35%-ánál [Becslés: fűtetlen lépcsőház, üres
szomszéd], és soha nem több a házénál.

**Példa:** 10 × 8 m-es lakás, köztes emelet, 6 m² ablak:
20% + 29,7% × 10/36 + 26% × (6/80 ÷ 0,15) = 20 + 8,25 + 13 ≈ **41%** egy ugyanilyen
korú és méretű ház fűtésének. Saroklakásként a legfelső emeleten ≈ **62%**.

**Honnan:** saroklakás, ha a lakás a fal végébe tapadt, vagy van ablaka vagy erkélye a sarok
felőli oldalon; legfelső emelet, ha a lakás szintje eléri a ház szintjeinek számát;
földszint, ha az 1. szinten (a földszinten) van.

**Hol hat most:** ott, ahol a fűtést az épületből kell becsülni, mert a gázszámlákban nem
látszik (például csak nyári számlák vannak).

## 3. Az erkély iránya és hossza (erkélyes napelem)

Kód: `report/BalconySolar.java` (a fal iránya: `calc/RoofPlanes.wallAzimuth`).

**Bemenet:** melyik falra rajzolta a felhasználó az erkélyt (tömbházban a lakás falára
magától kerül), és milyen hosszú.

**Lépések:**
1. Az épület körvonalát méterre váltjuk (mint a tetőnél), és az óramutatóval ellentétes
   irányba rendezzük, ahogy az app is számozza a falakat.
2. A fal kifelé néző iránya: a fal irányára merőleges, az épülettől elfelé.
   Égtájban: 0° észak, 90° kelet, 180° dél, 270° nyugat.
3. Két erkélynél (saroklakás) azt vesszük, amelyik közelebb néz a nap felé
   (északi féltekén dél, délin észak).
4. A PVGIS-t (az EU napsugárzási adatai) egy függőleges panelre kérdezzük, pontosan erre az
   irányra (PVGIS-ben 0 = dél, 90 = nyugat, −90 = kelet). Eddig csak dél, észak vagy
   „kelet és nyugat átlaga” lehetett.
5. A panelek száma a rajzolt hosszból: 3 m-től kettő, alatta egy (a 2026-11-22-i döntés
   szerint), a „kicsi / nagy” gomb helyett.
6. A jelentésben az irány nyolc égtájjal jelenik meg (pl. délnyugat).

**Nem a rajzból:** ha nincs rajzolt erkély, a régi válasz (dél / észak / kelet–nyugat) és
a méretgomb marad.

## 4. Árnyék a környező épületektől és fáktól

Kód: `calc/SunPath.java` (a nap helyzete), `calc/Shading.java` (az árnyék),
`report/DrawnScene.java` (mi van körülötte), felhasználja: `RooftopSolar`, `BalconySolar`.
PVGIS-ből: `PvgisClient.fetchDiffuseShare` (MRcalc, Kd).

**Mi vethet árnyékot:**
- a térkép épületei a felhasználó által megadott vagy becsült magassággal, a lebontottak
  nélkül;
- a térkép fái (ha nincs magasság: 8 m), a kivágottak nélkül;
- amit a felhasználó újként bejelölt: épület, egyéb (2 m), egyes fa, fasor (5 m-enként
  egy fa), facsoport; a fák magassága az app sávjaiból (4 / 7,5 / 15 / 22 m);
- erkélynél a saját épület is (pl. egy L alakú ház másik szárnya).

Az épület a körvonalán felhúzott függőleges hasáb. A fa koronája henger: sugara a magasság
negyede (1,5–4 m), a magasság 35%-ától a tetejéig [Becslés]. A fákat egész évben teljes
árnyékkal számoljuk (Gál Timea döntése: a térképen nem látszik, lombhullató-e).
250 m-nél távolabbit nem nézünk; a távoli horizontot a PVGIS már számolja.

**Hol mérjük:** a kiválasztott tetősíkokon kb. méterenként (legfeljebb kb. 40 pont), a
tető felszínén; lapos tetőn a paneleket 20°-kal a nap felé döntve vesszük [Becslés].
Erkélynél egy pont: az erkély közepe előtt 0,8 m-re, a padlója fölött 1 m-rel
(szintenként 4 m, mint az appban).

**A nap útja:** az év minden napján, minden órában (napidő szerint, 12 = dél) a nap
magassága és iránya [Cooper 1969, Duffie & Beckman]. Kolozsváron délben nyáron kb. 67°,
télen kb. 20°.

**Egy óra súlya:** a derült ég közvetlen fénye abban a magasságban [Meinel & Meinel:
1353 × 0,7^(légtömeg^0,678)] × mennyire merőlegesen éri a panelt. Ha a nap a panel
mögött van, az az óra nem számít.

**Árnyékban van-e:** a pontból a nap felé húzott egyenes áthalad-e egy épület vagy egy
lombkorona alatt. Ha igen, az az óra közvetlen fénye arról a pontról elvész.

**A veszteség:**
1. havonta: a közvetlen fény árnyékba eső része (a pontok és órák súlyozott átlaga);
2. az árnyék csak a közvetlen fényt veszi el; a szórt fény marad. A szórt rész havonta a
   PVGIS-ből jön (Kd, a helyre jellemző, több év átlaga); ha nem érhető el, 40% [Becslés];
3. a közvetlen fény aránya **a panelen** (nem a vízszintes talajon): a panel a téli alacsony
   nap felé fordul, ezért télen a vízszinteshez képest többszörös közvetlen fényt kap
   (Rb = a panelre eső ÷ a talajra eső közvetlen fény, ugyanazokból a derült órákból), és az
   égboltnak csak egy részét látja ((1 + cos dőlés) ÷ 2). A közvetlen arány a panelen =
   (1 − Kd) × Rb ÷ ((1 − Kd) × Rb + Kd × (1 + cos dőlés) ÷ 2). Ezt a PVGIS-szel való
   összevetés mutatta meg (2026-11-30): a vízszintes aránnyal 10,6%, a PVGIS 15,3% volt;
   javítva kb. 15%;
   a hónap termelésvesztesége = ez az arány × az árnyékba eső közvetlen fény;
4. az év vesztesége = a hónapoké, a havi termelés (PVGIS) szerint súlyozva.

A napelem éves termelését (kWh/kWp) ennyivel csökkentjük. A jelentés kiírja: hány százalék
vész el, és mi okozza a legtöbbet (melyik épület vagy fa, milyen messze, merre, milyen
magas). Megvan havonta is, és hogy naponta átlagosan hány órát van árnyékban a tető közepe
(diagramhoz).

**A jelentésben** (a tetős és az erkélyes oldalon, „Shade from what is around”): az éves
veszteség, a legtöbb árnyékot vető dolog, és havonta egy oszlop: a közvetlen napfény hány
százaléka esik árnyékba, és naponta hány órát van árnyékban a panelek közepe. A havi
termelés diagramja is a hónap saját árnyékával csökken (télen többel), nem egyenletesen.

**Ellenőrzés két független úton:**
1. *Horizont-módszer* (teszt): a tető közepéről minden irányban kiszámoljuk, milyen magasan
   takarnak az épületek és fák (1°-onként), és egy óra akkor árnyékos, ha a nap e horizont
   alatt van. Ez havonta 1 százalékponton belül ugyanazt adja, mint a fő számítás.
2. *PVGIS-szel* (élesben futtatható teszt, `ShadeAgainstPvgisLiveTest`): ugyanezt a
   horizontot a PVGIS-nek adjuk („userhorizon”), és a termelését nyitott horizonttal
   vetjük össze. A mi veszteségünknek 3 százalékponton belül kell lennie a PVGIS-éhez.

**Példa:** 10 × 6 m-es ház Kolozsváron, déli tetőfél, 15 m-re délre egy 20 m magas, 20 m
széles tömb: decemberben a közvetlen fény több mint fele árnyékba esik, júniusban semmi;
az év termeléséből a tartalék 40%-os szórt fénnyel kb. 15% vész el; közép-európai szórt
aránnyal és havi termeléssel kb. 13%. Egy tömb és egy fa a tető előtt (az élő tesztben):
mi kb. 15%, a PVGIS 15,3%. Nem számoljuk:
a szórt fény egy részét is kitakaró tömböt (kb. +1–2 pont) és a részben árnyékos panel
miatti nagyobb villamos veszteséget (optimalizáló nélkül).
