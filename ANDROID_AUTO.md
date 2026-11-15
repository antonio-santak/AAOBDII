# Android Auto dio (AAOBDII)

## Struktura

```
app/src/main/java/hr/fer/aaobdii/
├── MainActivity.java            (telefon: odabir adaptera, postavke) – nepromijenjeno
├── ObdManager.java              (singleton, Bluetooth + ELM327) – dodani getLiveResult(), getTroubleResult()
├── ObdPreferences.java          NOVO: čita postavke koje sprema MainActivity
├── obd/  transport/             (kolegin OBD kod) – nepromijenjeno
└── car/                         NOVO: Android Auto
    ├── ObdCarAppService.java    ulazna točka koju Android Auto veže (manifest)
    ├── ObdSession.java          jedna sesija na ekranu auta, prvi ekran
    ├── DashboardScreen.java     live vrijednosti / status veze
    ├── TroubleCodesScreen.java  DTC kodovi (03, 07, 0A) s opisima
    ├── CarConnector.java        spajanje na spremljeni adapter bez UI-ja na telefonu
    └── CarRefresh.java          ograničava osvježavanje ekrana na ~2/s
app/src/main/res/xml/automotive_app_desc.xml   NOVO
app/src/main/res/values/strings_car.xml        NOVO
```

## Tok podataka

```
OBD adapter ──BT SPP──▶ BluetoothTransport ─▶ Elm327 ─▶ ObdManager (worker nit)
                                                          │  liveResult / troubleResult
                                                          │  Listener.onObdUpdate() (glavna nit)
                              ┌───────────────────────────┴───────────────┐
                        MainActivity (telefon)                DashboardScreen / TroubleCodesScreen
                                                              CarRefresh ─▶ Screen.invalidate()
                                                              onGetTemplate() ─▶ ListTemplate ─▶ ekran auta
```

Sve radi u jednom procesu: Android Auto se veže na `ObdCarAppService`, a ekrani dohvaćaju isti
`ObdManager.get(context)` kao i MainActivity. Nema IPC-a ni dodatnog servisa.

## Pokretanje

1. U korijenski `gradle.properties` dodaj `android.useAndroidX=true`.
2. Na telefonu jednom otvori aplikaciju, dopusti Bluetooth i odaberi OBD adapter (sprema se adresa).
3. Android Auto → Postavke → više puta dodirni "Version" → developer settings → uključi **Unknown sources**
   (aplikacija nije s Play Storea pa je inače Android Auto ne prikazuje).
4. Testiranje bez auta: Desktop Head Unit (SDK Manager → SDK Tools → Android Auto Desktop Head Unit Emulator),
   na telefonu u Android Auto developer izborniku "Start head unit server", zatim
   `adb forward tcp:5277 tcp:5277` i pokreni `desktop-head-unit`.
