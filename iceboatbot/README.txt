ICE BOAT BOT - mod Fabric 1.21.4 (tylko klient)
================================================

JAK ZBUDOWAĆ (raz)
1. Zainstaluj Javę 21 (JDK), np. Temurin 21: https://adoptium.net
2. Rozpakuj ten folder, otwórz w nim terminal / wiersz poleceń i wpisz:
     Windows:    gradlew.bat build
     Linux/Mac:  ./gradlew build
   (pierwszy raz trwa kilka minut - pobiera Minecrafta i Fabric API)
3. Gotowy mod: build/libs/iceboatbot-1.0.0.jar

JAK ZAINSTALOWAĆ
- Fabric Loader 0.16.10+ dla Minecrafta 1.21.4 + Fabric API 0.119.x
- wrzuć iceboatbot-1.0.0.jar (NIE ten "-sources") do folderu .minecraft/mods

JAK UŻYWAĆ
- Y otwiera panel (klawisz zmienisz w Sterowanie -> "Ice Boat Bot").
- START mozesz kliknac kiedy chcesz. Bot ruszy dopiero, gdy siedzisz w lodce
  (jako kierowca) nad lodem (lod, packed ice, blue ice). Wyjscie z lodki wylacza bota.
- STOP zatrzymuje bota i oddaje Ci sterowanie.
- "-" / "+" zmienia agresywnosc: nizej = ostrozniej w zakretach, wyzej = szybciej.
- "Wyczysc pamiec trasy" kasuje zapamietane pola lodu i nauczone predkosci.
- Pamiec trasy jest w .minecraft/config/iceboatbot/ (osobno dla kazdego swiata/serwera).

JAK BOT DZIALA
- Co 2 ticki skanuje bloki wokol lodki: pole jest "jezdne", gdy ma lod pod soba
  i 2 wolne bloki nad soba. Reszta = sciana.
- Z mapy planuje trase promieniami (do 64 blokow w przod), wybiera srodek najdluzszego
  wolnego "okna", liczy limit predkosci z przyspieszenia bocznego i hamuje z wyprzedzeniem.
- Uczenie: po uderzeniu w sciane zmniejsza dozwolona predkosc na ostatnim odcinku,
  po czystym przejezdzie powoli ja zwieksza (mnoznik 0.35-1.25 na obszar 8x8 blokow).

OGRANICZENIA
- Jezdzi tylko po lodzie na jednym poziomie (bez gorek).
- Tor z tunelami nizszymi niz 2 bloki jest traktowany jako sciana.
- Na wielu serwerach autopilot jest zabroniony - uzywaj w singlu / na swoim serwerze.

WERSJA "ZNERFIONA"
- maksymalna predkosc ok. 20 bl/s (V_MAX w Pilot.java), agresywnosc max 1.0, nauczony mnoznik max 1.0.
- chcesz szybciej: zmien V_MAX (np. 4.0), zakres w BotController.changeAggressiveness i MAX_FACTOR w TrackMemory.

BUDOWANIE BEZ INSTALOWANIA JAVY (GitHub Actions)
1. Zaloz darmowe konto na github.com, utworz nowe repozytorium.
2. Wgraj do niego cala zawartosc tego folderu (razem z ukrytym folderem .github).
3. Zakladka "Actions" -> uruchomi sie build "build" -> po ok. 5 min kliknij go
   i na dole w "Artifacts" pobierz "iceboatbot-jar" (zip z plikiem .jar w srodku).
