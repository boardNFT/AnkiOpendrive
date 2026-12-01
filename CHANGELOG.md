# Changelog

Versionen der AnkiOpendrive-App. Jede Version erscheint als Release `vX.Y.Z` mit der Datei `AnkiOpendrive-X.Y.Z.apk`.
Die Versionsnummer steht in `app/build.gradle.kts` (`versionName`) und wird bei jeder neuen Test-Version erhöht.

## 0.3.0
- **Streckenscan:** Ein Auto fährt langsam eine Runde, erkennt jedes Teil (Gerade, Kurve links/rechts, Start) und zeichnet daraus eine Karte. Die Strecke wird gespeichert.
- **Live-Karte:** Neon-Rennstrecke mit Start-/Zielflagge, alle verbundenen Autos fahren als leuchtende Punkte mit.
- Rundenzähler im Hintergrund für alle Autos (Grundlage für den Rennmodus).

## 0.2.0
- Komplett neues Design: dunkles Neon-Rennlook, animiertes Logo, neues App-Icon, App heißt jetzt „OpenDrive“.
- Startseite mit Spielmodi-Kacheln.
- Neue Garage: findet alle Autos und LKWs, zeigt Modell, Farbe, Signal und Akku; „Alle verbinden“.
- Neue Verbindungsschicht für **mehrere Autos gleichzeitig**: jede Verbindung eigenständig, Befehle werden sauber nacheinander gesendet, automatische Wiederverbindung bei Abbruch.
- Neuer Fahrbildschirm: großer Gasregler, Tacho, Spuranzeige, Spurwechsel, Bremse, Wenden, Lichtfarbe und Scheinwerfer, Wechsel zwischen verbundenen Autos.
- Sicherheit: Autos stoppen, wenn die App in den Hintergrund geht.
- Alte Bildschirme bleiben unter „Werkstatt“ erreichbar.
- Korrigiert: Modellnamen von Corax, Hadion, Spektrix und Ghost.

## 0.1.1
- APK-Dateien und Releases tragen jetzt die Versionsnummer.

## 0.1.0
- Erster automatischer Build des OpenOverdrive-Stands (Suchen, Verbinden, Tempo, Spurwechsel, Licht, Akku, Diagnose).
