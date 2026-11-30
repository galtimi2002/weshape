# A rajzból számolt értékek – hogyan számolunk

Munkapéldány a végén elkészülő rövid PDF-hez (Timi, 2026-11-30). Csak azok a számítások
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

## Még jön
- Az erkély iránya (erkélyes napelem).
- Árnyék: a nap útja a helyen óránként, egész évben; mikor van árnyékban a tető vagy az
  erkély; az éves fényveszteség; mennyivel kevesebb a termelés.
