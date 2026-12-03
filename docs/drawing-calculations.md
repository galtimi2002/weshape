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

## 5. A mérnök válaszai (2026-12-03)

A mérnök átnézte a becsült értékeket. Az eredeti PDF a válaszaival:
`docs/expert/2026-12-drawing-calculations-engineer-answers.pdf` (ez a végleges, jóváhagyott változat).
Kék = rendben, marad; piros = változtatás vagy kiegészítés (Gál Timea: a piros a fontos).

| # | Becsült érték | A mérnök válasza | |
|---|---|---|---|
| 1 | Friss levegő: a ház hőveszteségének 20%-a | tömbházra rendben (22%); házakra lásd a 6. oldalt | piros |
| 2 | Falak / tető / padló: a maradék 55 / 27 / 18%-a | tömbházra rendben; házakra lásd a 6. oldalt | piros |
| 3 | A ház ablakai: az alapterület 15%-a | tömbházra rendben (ablakok 24%); házakra lásd a 6. oldalt | piros |
| 4 | A lakás legalább a ház fűtésének 35%-át kapja | rendben (becslés, forrás nélkül) | kék |
| 5 | Egy szint magassága: 4 m | **3,0 m** (az EU-átlag 2,9 m) | piros |
| 6 | Tetőhajlás: alacsony 15°, közepes 35°, meredek 45°; ha nincs megadva 35° | rendben | kék |
| 7 | 0,3 m szabadon a tetőn lévő dolgok körül; kémény 2 m² | **0,5 m a tető szélétől; 1 m a tetőablakok és szellőzők körül** (a szakértői válaszok szerint) | piros |
| 8 | Tájolási szorzók délhez képest | közepes szélességeken rendben; **a déli félgömbön É és D felcserélendő**; 15° szélesség alatt alig számít | piros |
| 9 | Lapostetőn a panelek 20°-ban dőlnek | **kelet–nyugati pároknál 5–10°; déli tájolásnál kb. 25°** | piros |
| 10 | Az L alakú ház egy tetőt kap a teljes alapterületre | rendben | kék |
| 11 | Az erkély árnyéka 0,8 m-re a közepe előtt, 1 m-rel a padlója fölött | rendben | kék |
| 12 | 3 m-es erkélytől két panel, alatta egy | **2 panel; a dugaszolható (plug-in) határ szerint korlátozva** | piros |
| 13 | A fa koronája henger: sugara a magasság negyede (1,5–4 m), a magasság 35%-ától a tetejéig | **sugár 0,3 × magasság; korona 0,25 × magasságtól; a 4 m-es felső határ elhagyandó** | piros |
| 14 | Fák magassága (térképes 8 m; jelölt 4 / 7,5 / 15 / 22 m; sorban 5 m-enként; „egyéb” 2 m) | rendben (forrás nélkül); ahol van fakataszter, azt kell használni | kék |
| 15 | A fák egész évben teljesen árnyékolnak | **lombtalanul 35–40% árnyék (lombosan kb. 85%)** | piros |
| 16 | Szórt arány 40%, ha a PVGIS nem érhető el | **besugárzási adatot kell használni; tartalék 0,45–0,5 mérsékelt, 0,2–0,3 száraz éghajlaton** | piros |
| 17 | 250 m-en túl semmi | rendben | kék |
| 18 | Ellenőrző pontok a tetőn: kb. méterenként, legfeljebb kb. 40 | rendben | kék |
| 19 | Nem számoljuk: a magas tömb az égbolt egy részét is takarja (+1–2 pont), és a részben árnyékos panel nagyobb villamos vesztesége | **nincs szorzó a +1–2 pontra; figyelmeztetés, ha a modulok több mint 40%-a árnyékban van** | piros |

### A mérnök kiegészítése: hová megy a hő, épülettípus és építési év szerint

Az egész hőveszteség %-ában. A hőhidak a falakban vannak; a sorok kerekítés miatt nem mindig adnak ki pontosan 100-at.

| Épület | Friss levegő | Ablakok | Falak | Tető | Padló | Középső szinti lakás |
|---|---|---|---|---|---|---|
| Tömbház, 3 szint (TABULA német példa) | 22 | 24 | 40 | 7 | 7 | – |
| Családi ház, 1900-ig | 11 | 12 | 54 | 15 | 8 | 33% |
| Családi ház, 1901–20 | 11 | 11 | 57 | 14 | 8 | 33% |
| Családi ház, 1921–45 | 11 | 10 | 56 | 15 | 8 | 33% |
| Családi ház, 1946–60 | 12 | 11 | 47 | 20 | 9 | 32% |
| Családi ház, 1961–75 | 12 | 11 | 50 | 19 | 9 | 32% |
| Családi ház, 1976–90 | 21 | 11 | 43 | 18 | 8 | 39% |
| Családi ház, 1991–2005 | 26 | 13 | 42 | 11 | 7 | 46% |
| Családi ház, 2005 után | 36 | 14 | 38 | 7 | 4 | 55% |

A mérnök megjegyzései: a tömbház sora a TABULA számítási módszer kidolgozott példájából
(507 m² ablak 3129 m² alapterületen, 16%). A házak sorai az olasz TABULA-brosúra mintaházaiból
(valós alapterület, térfogat, felület/térfogat arány, 2 fűtött szint, a kártyák U-értékei).
Forrással: ablakok az alapterület 12,5%-a (TABULA Olaszország), fűtetlen padlás 1991-től,
légcsere 0,40 (TABULA 4. táblázat, „magas” osztály), hőhidak 0,10 (TABULA példa). Forrás
nélkül: a tető és a padló egyenként az alapterület fele. A házak sorai csak családi házra.
A 2. oldal 26%-os ablakaránya tehát tömbházra illik; háznál 10–14%. A „középső szinti lakás”
egy 10 × 8 m-es, 6 m² ablakos lakás a ház fűtéséből; 1975-ig 35% alatt van, ott a 35%-os
alsó határ érvényes.

### A mérnök kiegészítése: mennyit számít az ablak típusa

Forrás: S6 (ablakok U-értékei, lásd a szakértői válaszokat). A hőveszteség az egyrétegű üveghez képest.

| Ablak | U-érték, egész ablak (W/m²K) | Hőveszteség az egyrétegűhöz képest |
|---|---|---|
| Egyrétegű üveg | 4,5–5,8 (4,8-cal számolva) | 100% |
| Régebbi kétrétegű | 2,5–3,3 (2,8) | kb. 55% |
| Újabb kétrétegű, low-e bevonat, gáztöltés | 1,1–1,6 (1,3) | kb. 25% |
| Háromrétegű | 0,6–1,0 (0,8) | kb. 15% |

Az S6 szerint egy rosszul szigetelt otthonban az ablakok a hőveszteség akár kb. 40%-át is
okozhatják. Ez módszer nélküli fogyasztói tanács, ezért felső határnak tekintendő.

### Ami ebből a kódba került (2026-12-03, Gál Timea döntéseivel)

Ez a fejezet az érvényes: ahol a fenti 1–4. fejezet mást mond, ott az itteni érték számít.

| # | Most így számolunk | Kód |
|---|---|---|
| 1–3 | A lakás hőveszteség-arányai a mérnök tömbházsora szerint: friss levegő 22%, ablakok 24%, falak 40%, tető 7%, padló 7% (előtte 20 / 26 / 29,7 / 14,6 / 9,7%). Az ablakok továbbra is az alapterület 15%-ához mérve. Döntés: a lakás mindig tömbházban van, ezért a tömbházsor. Példa: 10 × 8 m, középső szint, 6 m² ablak: 22% + 40% × 10/36 + 24% × (6/80 ÷ 0,15) ≈ 45% (előtte 41%). | `calc/FlatPosition.java` |
| 4 | Marad: legalább 35%. | |
| 5 | Egy szint 3 m (előtte 4 m): az erkély magassága az árnyékhoz, a szintekből számolt épületmagasság, és az appban a rajz és a súgószöveg (59 nyelven) is. | `report/BalconySolar.java`, `building/BuildingData.java`, app `home_answers.dart` |
| 6 | Marad. | |
| 7 | 1 m szabadon a tetőablakok, tetőkibúvók és egyéb dolgok körül (előtte 0,3 m): tetőablak (1 + 2) × (0,8 + 2) = 8,4 m², tetőkibúvó 3,5 × 3,5 = 12,25 m², egyéb 2,8 × 2,5 = 7 m²; kémény marad 2 m². Minden tetősík szélén 0,5 m szabadon: a sík (hossz − 1) × (mélység − 1) részét használjuk. Példa: 10 × 6 m-es, 35°-os nyeregtető déli fele 36,6 helyett 9 × 2,66 ≈ 24,0 m². | `calc/RoofPlanes.java`, `calc/KeptFree.java` |
| 8 | Már így működött: a déli félgömbön É és D felcserélve, 15° szélesség alatt minden tájolás egyformán számít. | `calc/SolarPv.java` |
| 9 | Lapostetőn a panelek 25°-ban, a napegyenlítő felé dőlnek (előtte 20°). Döntés: déli tájolás. | `calc/RoofPlanes.java` |
| 10–11 | Marad. | |
| 12 | Erkély: legfeljebb annyi panel, amennyit az ország plug-in határa enged (a panelek teljesítménye legfeljebb 10%-kal haladhatja meg az inverterét): 800 W-on két 430 W-os panel, 600 W-on egy. Svájc és Hollandia 600 W, máshol 800 W, forrásokkal: `docs/research/plug-in-limits.md`. | `report/BalconySolar.java` |
| 13 | Fakorona: sugár 0,3 × magasság (legalább 1,5 m, felső határ nélkül), a magasság 25%-ától a tetejéig (előtte ¼ × magasság, 1,5–4 m, 35%-tól). Az app ugyanígy rajzolja. | `calc/Shading.java`, app `home_3d.dart` |
| 14 | Marad (fakataszter, ahol van: későbbre). | |
| 15 | Egy fa a közvetlen fény 85%-át tartja vissza, egész évben (előtte 100%). Döntés: egész évben lombosnak vesszük, mert a térkép nem mondja meg, lombhullató-e. Két korona: 1 − 0,15² ≈ 98%; épület: 100%. | `calc/Shading.java` |
| 16 | Tartalék szórt arány 45% (előtte 40%); a PVGIS havi adata az elsődleges, mint eddig. Száraz éghajlatra (0,2–0,3) az app még nem tud éghajlatot megkülönböztetni. | `calc/Shading.java` |
| 17–18 | Marad. | |
| 19 | Nincs szorzó a +1–2 pontra. Ha az év közvetlen fényének több mint 40%-a árnyékos a paneleken, a jelentés keretben figyelmeztet: egy részben árnyékos sor többet veszíthet, optimalizáló vagy mikroinverter, vagy az árnyékos rész szabadon hagyása. | `calc/Shading.java`, `report/ShadeSection.java` |

A 6. oldal házsorai (épülettípus és építési év szerint) és az ablaktípusok U-értékei egyelőre csak
dokumentáció: családi háznál a fűtést nem ezek szerint bontjuk. A jóváhagyott PDF (HU + EN) ebből a
fájlból készül, és a `docs/` mappába kerül.
