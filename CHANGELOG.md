# Changelog

Versionen der AnkiOpendrive-App. Jede Version erscheint als Release `vX.Y.Z` mit der Datei `AnkiOpendrive-X.Y.Z.apk`.
Die Versionsnummer steht in `app/build.gradle.kts` (`versionName`) und wird bei jeder neuen Test-Version erhöht.

## 1.4.1
- **Keine Autos verbunden:** Startseite, Fahren, Rennen, Battle und Zeitfahren zeigen dann das pinke Ghost-Auto mit dem Hinweis und einem Knopf zur Garage.
- Kürzere Untertitel auf der Startseite, damit nichts abgeschnitten wird.
- Screenshots der App im README. Sie werden beim Build automatisch erzeugt.

## 1.4.0
- **Echte Autobilder:** Alle 19 Overdrive-Modelle haben jetzt Bilder nach Fotos deiner eigenen Autos, im gleichen reduzierten Neon-Stil. Unbekannte Modelle bekommen weiter die gezeichnete Grafik.
- **Auto-Detailseite:** In der Garage ein Auto antippen. Dort stehen Bild, Spitzname (umbenennbar), Level mit XP-Balken, Upgrades, Statistik (Runden, Strecke, Bestzeit, Rennen, Siege, Battles, K.O.) und der Akku-Zustand aus der Werkstatt. Von dort geht es direkt in die Werkstatt mit diesem Auto.
- **Level und Upgrades pro Auto:** Jedes Auto sammelt eigene Erfahrung (Runden, Rennplatzierungen, Battles, K.O.s) und steigt bis Level 20 auf. Pro Level gibt es einen Punkt für Tempo, Beschleunigung, Energie (Waffen laden schneller) oder Panzerung (weniger Schaden). Punkte lassen sich jederzeit neu verteilen.
- In der Garage zeigt jedes Auto sein Level. Ein pinker Punkt bedeutet: Es gibt Upgrade-Punkte zu verteilen.

## 1.3.0
- **Autos sehen ihren Vorbildern ähnlicher:** Jedes Overdrive-Modell hat jetzt eine eigene Form (Supersportwagen, Muscle-Car, Panzerwagen, Truck, Sattelzug) und seine typischen Farben und Muster, z. B. Thermo mit Flammen, Nuke mit Warnstreifen, Big Bang in Tarnfarben, x52 zweifarbig. Der reduzierte Neon-Stil bleibt.
- **Laufzeit-Test** in der Werkstatt: Das Auto fährt gemütlich, bis der Akku leer ist, und die App misst, wie lange er hält. Das Ergebnis landet im Verlauf.
- **Firmware:** Die Werkstatt zeigt die Firmware-Version und erklärt, wie man aktualisiert.
- **Akku-Pflege:** Tipps, was den Akkus wirklich hilft und was schadet.

## 1.2.0
- **Belastungstest nur abseits vom Lader:** Steht das Auto auf dem Ladegerät, ist der Test gesperrt und die App sagt, dass du es herunternehmen sollst. Auf dem Lader heißt die Anzeige jetzt „Ladespannung“ statt einer Akku-Bewertung.
- **Abschalten unter Last wird erkannt:** Bricht die Verbindung während des Tests ab, endet der Test sofort mit „Schaltet unter Last ab“ und hält fest, nach wie vielen Sekunden das passiert ist. Fährt das Auto gar nicht los, sagt die App das auch.
- **Neuer Ladestation-Test (1 min):** Prüft auf dem Lader, ob das Auto Ladekontakt hat und ob die Spannung steigt: „Lädt“, „Voll geladen“, „Lädt nicht“ oder „Kein Ladekontakt“.
- **Verlauf pro Auto:** Alle Tests und jeder Verbindungsabbruch werden dauerhaft gespeichert, auch über Neuverbinden und App-Neustart hinweg. Die Werkstatt fasst sie zu einem Gesamturteil zusammen (z. B. „3 Tests, 2× abgeschaltet, hält Ø 7 s“). Das Urteil steht auch in der Autoauswahl.
- Das Testergebnis bleibt sichtbar, auch wenn das Auto sich dabei getrennt hat.

## 1.1.0
- **Neue Werkstatt** (ersetzt den alten Klassik-Modus): Ein verbundenes Auto auswählen und alles auf einem Bildschirm prüfen. Räder drehen lassen (Regler und Langsam/Mittel/Schnell), Spur links/rechts, Wenden, Stopp, Lichtfarbe, Scheinwerfer und Blinken.
- **Akku-Analyse:** Spannung in Volt live mit Verlaufskurve. Neuer Belastungstest (30 s): misst im Stand, unter Fahrt und danach und sagt, ob der Akku in Ordnung, schwach, verschlissen oder leer ist.
- **Verbindungs-Diagnose:** Signalstärke, Versuche, Fehlschläge, Abbrüche und der letzte Fehler in Klartext. Akku- und Lader-Status aus dem Funksignal, auch wenn sich das Auto gar nicht verbinden lässt. Dazu Tipps für Autos, die nicht auftauchen.
- Garage: Verbinden/Trennen sind jetzt kleine runde Knöpfe und überdecken die Akku-Anzeige nicht mehr.
- Demo-Autos haben einen simulierten Akku. Thermo hat absichtlich einen schwachen Akku zum Ausprobieren des Tests.

## 1.0.0
- **Erste Schritte:** Auf der Startseite erklärt eine kurze Anleitung in vier Schritten, wie man loslegt. Mit „Verstanden“ ausblenden, in den Einstellungen wieder einschalten.
- Einstellungen: Rekorde löschen und Karriere zurücksetzen. Anzeige der gesammelten Karriere-Sterne.
- README auf Deutsch mit Überblick über alle Modi.

## 0.9.0
- **Karriere-Modus:** Neuer Menüpunkt „Karriere“ mit drei Ligen (Garagen-Liga, Neon-Cup, Mitternachtsserie) und je einem eigenen Rivalen (Funke, Vex, Nox). Neun Missionen gegen KI-Autos, die immer schwerer werden.
- Pro Mission bis zu drei Sterne: Ziel erreicht, Sieg, Sieg mit mindestens 2 Sekunden Vorsprung. Jede geschaffte Mission schaltet die nächste frei. Fortschritt wird gespeichert.
- Vor jeder Mission ein Briefing mit Rivalen-Spruch, Zielen und Auswahl deines Autos. Mit dem Demo-Modus komplett ohne echte Autos spielbar.

## 0.8.0
- **Demo-Modus:** In der Garage drei virtuelle Autos (Skull, Groundshock, Thermo) dazuschalten. Sie fahren auf einer virtuellen Ovalstrecke und funktionieren in allen Modi: Fahren, Streckenscan, Rennen, Battle, Zeitfahren. Ideal zum Ausprobieren ohne Strecke.
- Behoben: Nach „Bremse“ oder „Alle stoppen“ konnten noch wartende alte Gas-Befehle das Auto wieder beschleunigen. Bremsbefehle verwerfen jetzt die Warteschlange.
- Behoben: Bremsbefehle und normale Befehle konnten sich auf der Bluetooth-Verbindung überschneiden.
- Geht die App in den Hintergrund, werden laufende Rennen, Battles und Scans sauber abgebrochen.

## 0.7.0
- **Soundeffekte** (komplett im Code erzeugt): Startpiepen und Startsignal, Rundengong, Rekord-Fanfare, eigene Sounds für jede Waffe, Treffer und K.O., Verbindungston. In den Einstellungen abschaltbar.
- Verbinden ist robuster: Ein fehlgeschlagener erster Versuch (häufig bei Samsung) wird automatisch wiederholt.
- App bleibt im Hochformat, damit die Bedienelemente nicht verrutschen.

## 0.6.0
- **Zeitfahren:** Live-Rundenuhr, Abstand zum Rekord in Grün/Rot, letzte und beste Runde. Rekorde werden pro Auto und Strecke gespeichert, bei neuem Rekord blinkt das Auto gold.
- **Einstellungen:** Höchstgeschwindigkeit (z. B. für Kinder), federndes Gas (Loslassen = Bremsen), Neigungssteuerung (Handy kippen = Spurwechsel), Vibration.
- Behoben: Im Rennen reagierte der Gasregler nach dem Countdown teilweise nicht.

## 0.5.0
- **Battle-Modus** mit eigenem Waffenarsenal: Pulse, Railgun, EMP, Schild und Turbo. Energie lädt sich laufend auf, jede Waffe hat eine Abklingzeit.
- Treffer sind auf der Strecke spürbar: Das getroffene Auto blinkt rot und wird kurz langsamer. Beim K.O. bleibt es stehen und kommt nach 4 Sekunden zurück.
- KI-Kämpfer schießen, schützen sich und zünden den Turbo je nach Stufe.
- Lebens- und Energiebalken, K.O.-Zähler, Kampf-Ticker, Handy vibriert bei Treffern, Siegerbildschirm.
- Mit gescannter Strecke trifft man nur Autos, die wirklich vor einem fahren.
- KI-Fahrer für Rennen und Battle teilen sich jetzt eine gemeinsame Fahrlogik.

## 0.4.0
- **Rennmodus:** Startaufstellung mit beliebig vielen Autos, 1 bis 20 Runden.
- Jedes Auto ist entweder **du** oder ein **KI-Fahrer** in vier Stufen (Rookie, Profi, Ass, Legende). Die KI variiert das Tempo, bremst in Kurven, wechselt die Spur und hält das Rennen spannend.
- **Startampel auf den Autos:** Die Lichter zählen rot, rot, gelb, grün herunter, dazu eine große Ampel auf dem Handy.
- Live-Rangliste mit Runden, letzter und bester Rundenzeit, Live-Karte (wenn gescannt).
- **Podium** mit Gold, Silber, Bronze, Gesamtzeiten und Revanche-Knopf. Der Sieger blinkt gold.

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
