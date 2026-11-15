1) Preuzimanje Android Studija verzija Rabbit 2 verzije
2) kloniranje repozitorija sa kodom projekta
3) u Android Studiju otvori SDK Manager, pa karticu SDK Tools, i preuzmi paket Android Auto Desktop Head Unit Emulator
4) u postavkama android uređaja -> About phone -> Software information -> Build number -> kliknuti 7 puta -> uključiti developer mode
5) u postavkama android uređaja -> Developer options -> USB debugging -> ON
6) u postavkama android uređaja -> pronaći Android auto postavke -> Version -> kliknuti 10 puta -> kliknuti na tri točkice u gornjem desnom kutu -> Developer settings -> Unknown sources -> Yes
7) u cmd na računalu -> set PYTHONUTF8=1 -> python -m pip install ELM327-emulator
8) Windows settings -> Bluetooth -> More Bluetooth settings -> COM ports -> Add new port -> Incomming -> OK
9) u cmd -> elm -p COM5 (ili koji je COM već dao windows iz predhodnog koraka)
10) spoji mobitel na računalo USB kablom
11) spoji mobitel na računalo bluetooth konekcijom
12) u Android studiju podesiti output lijevo od zelenog trokuta "Run" da bude Vaš povezani uređaj
13) pokrenite build pozivom "Run" (zeleni trokut)
14) u aplikaciji -> Select adapter -> povezano računalo -> Connect (nekad je automatski povezan)
15) u postavkama android uređaja -> pronaći Android auto postavke -> klikni na tri točkice u gornjem desnom kutu -> Start head unit server
16) u novom cmd prozoru -> cd %LOCALAPPDATA%\Android\Sdk\platform-tools -> adb -d forward tcp:5277 tcp:5277 -> cd %LOCALAPPDATA%\Android\Sdk\extras\google\auto -> desktop-head-unit.exe
17) za testiranje u prvi cmd prozor upišie: emulator.answer['SPEED'] = '<header>7E8</header><size>03</size><subd>41 0D 58</subd>'
                                            emulator.answer['RPM'] = '<header>7E8</header><size>04</size><subd>41 0C 36 00</subd>'