# Android Auto dio (AAOBDII)

## Struktura

```
app/src/main/java/hr/fer/aaobdii/
├── MainActivity.java            telefon, početni ekran: status veze, kazaljke, vrijednosti po grupama
├── ChooseDataActivity.java      odabir prikazanih podataka (prvo pokretanje i Postavke), najviše 12
├── SettingsActivity.java        postavke: podaci, interval, adapter, protokol
├── ToolsActivity.java           dijagnostički alati (bivši MainActivity): info, PID-ovi, DTC, log, CSV
├── ConnectionFlow.java          Bluetooth dozvola, uključivanje, odabir adaptera i spajanje s telefona
├── LiveScreens.java             zaustavlja live očitavanje kad ga ne prikazuje nijedan ekran
├── ObdManager.java              (singleton, Bluetooth + ELM327) – dodani getLiveResult(), getTroubleResult()
├── ObdPreferences.java          sve postavke (adapter, protokol, interval, odabrani PID-ovi), za telefon i auto
├── ui/                          zajedničko telefonu i autu
│   ├── Metric.java              jedna vrijednost: grupa, način prikaza (kazaljka, prsten, traka, broj),
│   │                            raspon i zone (hladno, upozorenje)
│   ├── Metrics.java             katalog svih vrijednosti po grupama, preporučeni odabir
│   ├── GaugePainter.java        crta kazaljku (telefon: DialView, auto: kartica)
│   └── DialView.java  BarView.java  Views.java
├── obd/  transport/             (kolegin OBD kod) – nepromijenjeno
└── car/                         Android Auto
    ├── ObdCarAppService.java    ulazna točka koju Android Auto veže (manifest)
    ├── ObdSession.java          jedna sesija na ekranu auta, prvi ekran; broji aktivne sesije
    ├── DashboardScreen.java     live vrijednosti kao kartice / status veze
    ├── CardPainter.java         crta kartice (slike za GridTemplate)
    ├── TroubleCodesScreen.java  DTC kodovi (03, 07, 0A) s opisima
    ├── CarConnector.java        spajanje na spremljeni adapter bez UI-ja na telefonu
    └── CarRefresh.java          ograničava osvježavanje ekrana na ~2/s
app/src/main/res/xml/automotive_app_desc.xml
app/src/main/res/values/strings_car.xml
```

## Ekrani na telefonu

- **Prvo pokretanje** otvara `ChooseDataActivity` ("Odaberite podatke"). Vrijednosti su podijeljene u grupe
  (Vožnja, Motor, Temperature, Gorivo, Zrak i ispuh, Električni sustav, Udaljenost i brojači), preporučene
  (`Pids.LIVE_DEFAULT`) su već označene. Pretraga, "Preporučeno", "Poništi sve", najviše 12 vrijednosti.
  Kad je vozilo prepoznato, vrijednosti koje ne podržava označene su s "Ovo vozilo ne šalje ovu vrijednost".
- **MainActivity** je nadzorna ploča. Gore je status veze s jednim gumbom za sljedeći korak
  (Odaberi adapter / Spoji / Odustani / Pokušaj ponovno / Pauziraj / Nastavi). Pri pokretanju se sama spaja na spremljeni
  adapter i pokreće live očitavanje. Brzina i okretaji su kazaljke (okretomjer s crvenom zonom), ostalo su
  kartice po grupama; postoci, temperature i napon imaju traku. Traka je plava kad je hladno, a vrijednost
  i traka su crvene izvan granica upozorenja (iste granice kao u autu).
  Odabrane vrijednosti koje vozilo ne podržava su skrivene i navedene u napomeni s gumbom "Promijeni".
  Izbornik: Prikazani podaci, Dijagnostički alati, Postavke, Prekini vezu.
- **SettingsActivity**: Prikazani podaci (isti ekran za odabir, gumb "Spremi"), Interval osvježavanja,
  OBD adapter, Protokol, Dijagnostički alati.
- **ToolsActivity** je stari glavni ekran sa svim funkcijama. Interval i protokol su premješteni u Postavke,
  a gumb "Prikazani podaci" otvara odabir podataka.

Svi tekstovi u aplikaciji su na hrvatskom. Opisi kodova grešaka (`assets/dtc_codes.properties`) ostali su
na engleskom jer su to standardni SAE opisi koje koriste servisni priručnici.

## Ekran u autu

Android Auto ne dopušta vlastite poglede, samo predloške. `DashboardScreen` je uvijek `GridTemplate` s istim
naslovom, pa su promjene stanja osvježavanja predloška, a ne novi ekrani (Android Auto ih ograničava).
Svaka stavka mreže je kartica: `CardPainter` crta sliku 256 × 256 px sa zaobljenim kutovima, vizualizacijom
i velikom vrijednošću, a naslov ispod kartice (ime vrijednosti) ispisuje Android Auto.

- Brzina i okretaji: kazaljka; okretomjer ima crvenu zonu od 6500 o/min.
- Temperature i napon: prsten koji se puni do vrijednosti. Hladno je plavo (npr. rashladna tekućina ispod
  60 °C), iznad granice upozorenja crveno (rashladna tekućina od 110 °C, ulje od 130 °C, napon ispod 11,8 V
  ili od 15 V). Zone su blago obojane na prstenu.
- Postoci: traka; razina goriva do 10 % je crvena.
- Ostalo: samo velika vrijednost s jedinicom.
- Boje kartica slijede `CarContext.isDarkMode()`.

Stanja:

- Spajanje, inicijalizacija, prepoznavanje vozila: učitavanje.
- Nije spojeno / vozilo ne odgovara: jedna kartica s razlogom, dodir ponovno spaja. Ako nedostaje Bluetooth
  dozvola, dodir (samo u parkiranom vozilu) otvara upit za dozvolu na telefonu.
- Spojeno: isti odabir kao na telefonu (`ObdPreferences.livePids`), samo PID-ovi koje vozilo podržava,
  poredani po grupama. Broj kartica je ograničen `ConstraintManager` limitom za mrežu. Naslovi kartica se
  ne mijenjaju između osvježavanja, mijenja se samo slika.
- Live zaustavljen: kartica "Podaci uživo pauzirani", dodir ga ponovno pokreće.
- Zadnja kartica, "Kodovi grešaka", otvara `TroubleCodesScreen`.
- Veličina kartica: traži se `GridTemplate.ITEM_SIZE_LARGE` (eksperimentalno u Car App Library 1.7);
  Android Auto koji to ne podržava prikazuje kartice u zadanoj veličini.

## Tok podataka

```
OBD adapter ──BT SPP──▶ BluetoothTransport ─▶ Elm327 ─▶ ObdManager (worker nit)
                                                          │  liveResult / troubleResult
                                                          │  Listener.onObdUpdate() (glavna nit)
                              ┌───────────────────────────┴───────────────┐
              MainActivity / ToolsActivity (telefon)          DashboardScreen / TroubleCodesScreen
              DialView, BarView, kartice                      CarRefresh ─▶ Screen.invalidate()
                                                              onGetTemplate() ─▶ ListTemplate ─▶ ekran auta

ChooseDataActivity, SettingsActivity ─▶ ObdPreferences ─▶ MainActivity, ToolsActivity,
                                                          DashboardScreen, CarConnector
```

Sve radi u jednom procesu: Android Auto se veže na `ObdCarAppService`, a ekrani dohvaćaju isti
`ObdManager.get(context)` kao i ekrani na telefonu. Nema IPC-a ni dodatnog servisa.

Telefon i auto dijele jednu vezu:

- Live očitavanje traje dok je vidljiv barem jedan od ekrana `MainActivity`, `ToolsActivity` ili
  `DashboardScreen` (`LiveScreens`).
- Zatvaranje aplikacije na telefonu prekida vezu samo ako nema aktivne Android Auto sesije
  (`ObdSession.isActive()`).
- Promjena podataka ili intervala na telefonu odmah ponovno pokreće live očitavanje ako je bilo pokrenuto,
  a auto pri sljedećem osvježavanju prikazuje novi odabir. `CarConnector` koristi protokol odabran u Postavkama.

## Pokretanje

1. U korijenski `gradle.properties` dodaj `android.useAndroidX=true`.
2. Na telefonu jednom otvori aplikaciju, odaberi podatke za prikaz, dodirni "Odaberi adapter", dopusti Bluetooth
   i odaberi OBD adapter (sprema se adresa; kasnije se mijenja u Postavke → OBD adapter).
3. Android Auto → Postavke → više puta dodirni "Version" → developer settings → uključi **Unknown sources**
   (aplikacija nije s Play Storea pa je inače Android Auto ne prikazuje).
4. Testiranje bez auta: Desktop Head Unit (SDK Manager → SDK Tools → Android Auto Desktop Head Unit Emulator),
   na telefonu u Android Auto developer izborniku "Start head unit server", zatim
   `adb forward tcp:5277 tcp:5277` i pokreni `desktop-head-unit`.
