# allpairs-java – Dokumentation

Pairwise-Testfallgenerator in Java, hervorgegangen aus einer Portierung von
[allpairspy](https://github.com/thombashi/allpairspy) 2.5.1.

Die Dokumentation hat zwei Teile:

- **[Teil A](#teil-a-für-anwender)** richtet sich an alle, die Testfalldefinitionen in Excel
  pflegen. Er erklärt, was der Generator aus einer Definition macht und worauf beim Schreiben von
  Bedingungen und Formeln zu achten ist.
- **[Teil B](#teil-b-technik)** beschreibt für Entwickler die API und den internen Aufbau:
  Datenstrukturen, Ablauf und die Stellen, an denen das Verhalten nicht aus dem Code allein
  ersichtlich ist. Der Code selbst ist bewusst sparsam kommentiert.

## Inhalt

- [Teil A: Für Anwender](#teil-a-für-anwender)
  - [Herkunft](#herkunft)
  - [Was der Generator macht](#was-der-generator-macht)
  - [Was eine Definition enthalten kann](#was-eine-definition-enthalten-kann)
  - [Ausdrücke schreiben](#ausdrücke-schreiben)
  - [Gut zu wissen](#gut-zu-wissen)
  - [Was geprüft ist](#was-geprüft-ist)
- [Teil B: Technik](#teil-b-technik)
  - [1. Überblick](#1-überblick)
  - [2. Öffentliche API](#2-öffentliche-api)
  - [3. Datenmodell](#3-datenmodell)
  - [4. Initialisierung](#4-initialisierung)
  - [5. Constraint-Propagation](#5-constraint-propagation)
  - [6. Suche nach einem Testfall](#6-suche-nach-einem-testfall)
  - [7. Erzeugen der Testsuite](#7-erzeugen-der-testsuite)
  - [8. Bereits getestete Testfälle](#8-bereits-getestete-testfälle)
  - [9. Verteilung](#9-verteilung)
  - [10. Berechnete Parameter und bedingte Werte](#10-berechnete-parameter-und-bedingte-werte)
  - [11. Ausdrücke (`allpairs.jexl`)](#11-ausdrücke-allpairsjexl)
  - [12. Parität mit allpairspy](#12-parität-mit-allpairspy)
  - [13. Grenzwerte und Komplexität](#13-grenzwerte-und-komplexität)
  - [14. Tests](#14-tests)

## Teil A: Für Anwender

### Herkunft

- Der Generator ist eine Portierung der freien Python-Bibliothek
  [allpairspy](https://github.com/thombashi/allpairspy) (Version 2.5.1, MIT-Lizenz), die
  anschließend erweitert wurde.
- **Portierung, Erweiterungen, automatische Tests und diese Seite wurden vollständig vom
  KI-Modell Claude Fable 5.2 (Anthropic) erstellt.** Anforderungen und Entscheidungen kamen von
  uns; den Code hat das Modell geschrieben.

Was geprüft ist und was nicht, steht am Ende von Teil A unter [Was geprüft ist](#was-geprüft-ist).

### Was der Generator macht

Eine Testfalldefinition besteht aus **Parametern** und ihren möglichen **Werten**. Alle
Kombinationen aller Werte zu testen ist bei 30 Parametern unmöglich. Der Generator erzeugt
stattdessen eine kleine Menge von Testfällen, in der trotzdem **jedes Wertepaar zweier
verschiedener Parameter mindestens einmal vorkommt** („Pairwise“). Dahinter steht die Erfahrung,
dass die meisten Fehler von einem einzelnen Wert oder vom Zusammenspiel zweier Werte ausgelöst
werden.

So geht er vor:

1. Er merkt sich, welche Wertepaare schon in einem Testfall vorkommen.
2. Einen neuen Testfall baut er Parameter für Parameter auf und nimmt jeweils den Wert, der mit
   den schon gewählten Werten die meisten **neuen** Paare bildet.
3. Würde ein Wert gegen eine Bedingung verstoßen, nimmt er den nächstbesten.
4. Das wiederholt er, bis alle erlaubten Paare vorkommen.

Das Ergebnis ist eine kleine, aber nicht garantiert die kleinstmögliche Menge von Testfällen.

### Was eine Definition enthalten kann

| Baustein | Bedeutung |
|---|---|
| Parameter mit Werteliste | Der Generator wählt für jeden Testfall einen der Werte. |
| Bedingung (Constraint) | Ein Ausdruck, der für jeden Testfall wahr sein muss, z. B. `!(marke == 'Y' && system == '98')`. |
| Berechneter Parameter | Wird nicht gewählt, sondern per Formel aus anderen Parametern berechnet, z. B. `betrag * satz + 10`. |
| Bedingte Werte | Ein Parameter, dessen Werteliste von Bedingungen abhängt (mehrere Zeilen mit je einer Bedingung). |
| Verteilung | Legt fest, welchen Wert ein Parameter bekommt, wenn es für die Abdeckung egal ist. |
| Vorhandene Testfälle | Bereits getestete Testfälle, die übernommen und nicht noch einmal erzeugt werden. |

#### Bedingungen

- Eine Bedingung darf beliebig viele Parameter verwenden, auch berechnete.
- Jeder erzeugte Testfall erfüllt alle Bedingungen.
- Paare, die durch die Bedingungen unmöglich sind, werden erkannt und nicht verlangt. Alle
  anderen Paare kommen garantiert vor.
- Je weniger Parameter eine Bedingung verwendet, desto schneller arbeitet der Generator. Lieber
  mehrere kleine Bedingungen als eine große.

#### Berechnete Parameter

- Sie stehen in jedem Testfall und können in Bedingungen und in anderen Formeln verwendet werden.
- Mehrere Zeilen mit Bedingung und Formel sind möglich; es gilt die **erste** Zeile, deren
  Bedingung zutrifft. Eine Zeile ohne Bedingung bedeutet „sonst“ und muss die letzte sein.
  Trifft keine Zeile zu, ist der Parameter leer.
- Berechnete Parameter dürfen sich nicht gegenseitig im Kreis verwenden.
- Für berechnete Parameter wird keine Paar-Abdeckung angestrebt; ihre Werte ergeben sich aus der
  Formel.

#### Bedingte Werte

Die möglichen Werte eines Parameters können von anderen Parametern abhängen:

```
wenn foo > 3:  bar ist einer von A, B, C
wenn foo < 1:  bar ist einer von C, D, E, F
sonst:         bar ist leer
```

- Treffen mehrere Zeilen zu, sind die Werte **aller** zutreffenden Zeilen erlaubt. Die
  Reihenfolge der Zeilen spielt keine Rolle.
- Trifft keine Zeile zu, ist der Parameter in diesem Testfall leer, außer es gibt eine letzte
  Zeile ohne Bedingung („sonst“).
- Die Wertelisten selbst sind fest; nur die Bedingungen sind Ausdrücke.

#### Verteilung

An vielen Stellen ist es für die Abdeckung egal, welchen Wert ein Parameter in einem Testfall
hat: Jedes Paar, das der Testfall mit diesem Wert abdeckt, ist auch durch einen anderen Testfall
abgedeckt. Nachdem die Testfälle erzeugt sind, wird für jede solche Stelle die Verteilung des
Parameters gefragt, welchen Wert sie bekommen soll.

| Verteilung | Wirkung |
|---|---|
| gleichmäßig (Standard) | Es wird der Wert genommen, der in den wenigsten Testfällen vorkommt. |
| bevorzugter Wert | Es wird der angegebene Wert genommen, wo immer er möglich ist. |
| eigene Funktion | Bekommt die möglichen Werte mit ihrer bisherigen Häufigkeit und wählt einen davon. |
| keine | Die Werte bleiben, wie die Suche sie gewählt hat. |

- Abdeckung und Bedingungen haben immer Vorrang; die Verteilung ändert weder die Abdeckung noch
  die Anzahl der Testfälle.
- Werte, die aus vorhandenen Testfällen übernommen wurden, bleiben. Die Verteilung gilt für neue
  Testfälle und für die Lücken, die in vorhandenen Testfällen gefüllt wurden.
- Ein bevorzugter Wert wirkt bei Parametern mit wenigen Werten stark, bei den größten Parametern
  kaum: Jeder andere Wert braucht mindestens so viele Testfälle, wie der größte der übrigen
  Parameter Werte hat.

#### Vorhandene Testfälle

Bereits getestete Testfälle können mitgegeben werden. Sie müssen nicht mehr zur aktuellen
Definition passen:

| Situation | Was passiert |
|---|---|
| Testfall passt vollständig | bleibt unverändert |
| Ein Parameter ist neu hinzugekommen | der Wert wird ergänzt |
| Ein Wert ist nicht mehr gültig | der Wert wird neu vergeben, der Rest bleibt |
| Ein Parameter wurde entfernt | wird ignoriert |
| Testfall verstößt gegen eine Bedingung und lässt sich nicht reparieren | entfällt |
| Testfall kommt doppelt vor | der zweite entfällt |

Berechnete Parameter werden dabei immer neu berechnet. Das Ergebnis weist aus, wie viele
Testfälle **unverändert**, **geändert**, **neu erzeugt** und **entfallen** sind.

### Ausdrücke schreiben

Bedingungen und Formeln werden als Ausdrücke geschrieben. Parameter spricht man über ihren Namen
an.

| Zweck | Schreibweise | Beispiel |
|---|---|---|
| Rechnen | `+ - * / %`, Klammern | `(betrag + gebühr) * 2` |
| Vergleichen | `== != < <= > >=` | `alter >= 18` |
| Verknüpfen | `&&` (und), `\|\|` (oder), `!` (nicht) | `a > 1 && !(b == 2 \|\| c == 3)` |
| Ist einer von | `=~ [...]` | `status =~ ['neu', 'offen']` |
| Ist keiner von | `!~ [...]` | `status !~ ['storniert']` |
| Text | in `'...'` oder `"..."` | `marke == 'Brand X'` |
| Text beginnt / endet mit | `=^` / `=$` | `code =^ 'DE'` |
| Wenn-dann-sonst | `bedingung ? wert1 : wert2` | `alter < 18 ? 'Kind' : 'Erwachsen'` |
| Leerer Wert | `null` | `rabatt == null` |
| Ersatz für leeren Wert | `??` | `rabatt ?? 0` |
| Datum vergleichen | `< <= > >=` | `beginn < ende` |
| Datum angeben | `date('JJJJ-MM-TT')` | `ende < date('2026-12-01')` |
| Tage zwischen zwei Daten | `days(von, bis)` | `days(beginn, ende) >= 30` |
| Volle Monate zwischen zwei Daten | `months(von, bis)` | `months(beginn, ende) >= 6` |
| Volle Jahre zwischen zwei Daten | `years(von, bis)` | `years(geburtstag, stichtag) >= 18` |
| Datum verschieben | `.plusDays(n)`, `.plusMonths(n)` | `beginn.plusDays(30) > ende` |

**Parameternamen** dürfen in Ausdrücken Buchstaben (auch Umlaute und ß), Ziffern und Unterstriche
enthalten und nicht mit einer Ziffer beginnen. Leerzeichen, Punkte und Bindestriche in Namen
funktionieren nicht.

#### Stolpersteine

- `7 / 2` ergibt 3: Die Division zweier ganzer Zahlen ist eine Ganzzahldivision. Für 3.5
  `7 / 2.0` schreiben.
- **`//` leitet einen Kommentar ein.** Der Rest des Ausdrucks wird stillschweigend ignoriert.
- Eine Potenz-Schreibweise gibt es nicht; statt `a ** 2` `a * a` schreiben.
- Vergleiche lassen sich nicht verketten: statt `1 < x < 5` `1 < x && x < 5` schreiben.
- Die Differenz zweier Datumswerte gibt es nicht; dafür `days(beginn, ende)`, `months(…)` oder
  `years(…)`. Gezählt werden nur volle Monate bzw. Jahre; liegt `bis` vor `von`, ist das Ergebnis
  negativ.
- Wahrheitswerte und der leere Wert werden kleingeschrieben: `true`, `false`, `null`.

#### Fehlermeldungen

Ausdrücke werden streng ausgewertet. Statt stillschweigend „falsch“ zu liefern, bricht der
Generator mit einer Meldung ab, die den Ausdruck nennt:

- bei einem Tippfehler in einem Parameternamen oder einer Funktion,
- bei einem Syntaxfehler,
- bei einer Division durch null,
- wenn eine Bedingung nicht wahr oder falsch ergibt (z. B. `betrag + 1`),
- wenn mit einem leeren Wert gerechnet oder verglichen wird.

Der letzte Punkt betrifft vor allem Parameter mit bedingten Werten, die leer sein können. Dort
zuerst prüfen: `rabatt != null && rabatt > 10`.

### Gut zu wissen

- **Die Reihenfolge der Parameter beeinflusst das Ergebnis.** Dieselbe Definition liefert immer
  dieselben Testfälle. Wird ein Parameter umsortiert, entsteht eine andere, ebenso gültige
  Menge.
- **Widersprüchliche Bedingungen** führen dazu, dass bestimmte Werte nie vorkommen oder gar kein
  Testfall entsteht. Kommt ein Wert im Ergebnis nicht vor, schließen ihn die Bedingungen aus.
- **Die Zahl der Testfälle** wird vor allem von den Parametern mit den meisten Werten bestimmt:
  Zwei Parameter mit je 8 Werten brauchen allein schon mindestens 64 Testfälle.
- **Datumswerte** müssen in Excel als echtes Datum stehen, nicht als Text.

### Was geprüft ist

**Automatisch getestet (232 Tests):**

- In 186 Fällen wird das Ergebnis mit dem der ursprünglichen Python-Bibliothek verglichen. Ohne
  Bedingungen und ohne Verteilung sind die Testfälle für Paare identisch.
- In all diesen Fällen wird durch vollständiges Durchprobieren nachgewiesen, dass genau die
  erlaubten Kombinationen vorkommen.
- Jede der oben genannten Schreibweisen für Ausdrücke, einschließlich der Stolpersteine, ist
  durch einen Test belegt.
- Vorhandene Testfälle, Verteilung, berechnete Parameter und bedingte Werte haben eigene Tests.

**Nicht geprüft:**

- **Echte Definitionen:** Alle Laufzeiten stammen aus künstlichen Beispielen. Mit unseren
  echten Excel-Dateien wurde noch nicht gemessen.
- **Kleinstmögliche Anzahl:** Wie nah die Zahl der Testfälle am Minimum liegt, wurde nicht
  untersucht.
- **Laufzeit im Extremfall:** Sehr verschachtelte Bedingungen können weiterhin langsam sein.

## Teil B: Technik

### 1. Überblick

Der Generator ist eine Portierung von [allpairspy](https://github.com/thombashi/allpairspy) 2.5.1
(MIT-Lizenz), erweitert um Constraint-Propagation, vollständige Abdeckung, berechnete Parameter,
bedingte Werte, Verteilung und die Übernahme bereits getesteter Testfälle. Java 21, einzige
Laufzeitabhängigkeit ist (optional) Apache Commons JEXL 3 für das Paket `allpairs.jexl`.

#### Dateien

| Datei | Sichtbarkeit | Aufgabe |
|---|---|---|
| `AllPairs` | öffentlich | Der eigentliche Pairwise-Kern: Items anlegen, Abdeckung buchführen, Ablauf der beiden Phasen, Übernahme bereits getesteter Testfälle. |
| `AllPairsBuilder` | öffentlich | Sammelt die Konfiguration; `generate()` startet einen Lauf. |
| `Result` | öffentlich | Ergebnis eines Laufs: Zeilen und Anzahlen. |
| `Constraint` | öffentlich | Prädikat plus die Namen der Parameter, von denen es abhängt. |
| `Computed` | öffentlich | Berechneter Parameter, optional mit Fallunterscheidung. |
| `ConditionalValues` | öffentlich | Bedingte Werte; wird zu Werteliste plus Constraint. |
| `Distribution` | öffentlich | Funktion, die freie Werte wählt, mit Fabrikmethoden. |
| `Values` | öffentlich | `merge` für Wertelisten aus mehreren Quellen. |
| `Distributions` | paketintern | Die vorgefertigten Verteilungen. |
| `Parameters` | paketintern | Namen der generierten Parameter, berechnete Parameter (Prüfung, Scopes, Auswertung) und Aufbau der Ergebniszeilen. |
| `ConstraintNetwork` | paketintern | Scopes, Komponenten, Domänen, Propagation und Ergebnis-Cache der Constraints. |
| `Weighting` | paketintern | Gewichtet und sortiert die Kandidaten eines Parameters (aus allpairspy). |
| `Distributor` | paketintern | Prüft die Verteilungen und führt den Verteilungsdurchlauf aus. |
| `RowSearch` | paketintern | Backtracking-Suche nach einem einzelnen Testfall, einschließlich Wahl des nächsten Parameters. |
| `CombinationCursor` | paketintern | Zählt alle n-stelligen Kombinationen auf. |
| `PairsStorage`, `Node` | paketintern | Abgedeckte Kombinationen und Nutzungsstatistik (aus allpairspy). |
| `Item` | paketintern | Ein Parameterwert mit Id und Suchzustand. |
| `PendingRow`, `OpenRow` | paketintern | Hilfs-Records der Ablaufsteuerung. |
| `jexl/Expressions`, `jexl/DateFunctions` | öffentlich | Constraints, berechnete Parameter und bedingte Werte aus Text. |

#### Ablauf eines Laufs

```
AllPairs.builder(parameters)…generate()
  └─ new AllPairs(builder)                    Abschnitt 4
       ├─ Parameters, Items, ConstraintNetwork, Weighting, Distributor anlegen
       ├─ network.propagateInitially()        Basisdomänen
       ├─ findImpossibleCombinations()        früh erkennbare unmögliche Kombinationen
       └─ addPreviouslyTested(row) je Zeile   Abschnitt 8
  └─ run()                                    Abschnitt 7
       ├─ lückenhafte bereits getestete Testfälle vervollständigen
       ├─ nextGenerated() bis null            gierige Phase, dann Vervollständigungsphase
       ├─ distributor.distribute()            Abschnitt 9
       └─ Result aufbauen
```

Eine `AllPairs`-Instanz und ihre Hilfsobjekte gehören zu genau einem Lauf, ist nicht wiederverwendbar und nicht
threadsicher. Der Builder kann mehrfach `generate()` aufrufen; jeder Aufruf erzeugt eine neue
Instanz. Der Lauf ist deterministisch: gleiche Eingabe in gleicher Reihenfolge ergibt dieselbe
Testsuite.

### 2. Öffentliche API

```java
SequencedMap<String, List<?>> parameters = new LinkedHashMap<>();
parameters.put("brand", List.of("Brand X", "Brand Y"));
parameters.put("os", List.of("98", "NT", "2000", "XP"));

Result result = AllPairs.builder(parameters)
        .constraints(constraints)
        .computed(computed)
        .previouslyTested(oldRows)
        .passThrough(List.of("testCaseName"))
        .distribution("brand", Distribution.preferred("Brand X"))
        .generate();
```

#### `AllPairsBuilder`

| Methode | Bedeutung | Standard |
|---|---|---|
| `AllPairs.builder(parameters)` | Werte je Parameter. Die Reihenfolge der `SequencedMap` ist die Parameterreihenfolge; sie bestimmt Spaltenreihenfolge und Ergebnis. Jeder Parameter braucht mindestens einen Wert. | – |
| `constraints(List<Constraint>)` | Regeln, die jeder Testfall erfüllt. | keine |
| `computed(List<Computed>)` | Berechnete Parameter; werden in dieser Reihenfolge an jeden Testfall angehängt. | keine |
| `previouslyTested(List<Map<String, ?>>)` | Bereits getestete Testfälle, auch unvollständige oder veraltete; `null` erlaubt. | keine |
| `passThrough(List<String>)` | Namen von Angaben (z. B. Testfall-ID), die aus bereits getesteten Testfällen unverändert übernommen werden. | keine |
| `n(int)` | Größe der abzudeckenden Kombinationen (2 = Paare, 3 = Tripel …). | 2 |
| `distribution(name, Distribution)` | Verteilung für einen Parameter. | `balanced()` |
| `distributions(Map<String, Distribution>)` | Mehrere Verteilungen auf einmal, nach Parametername. Wirkt wie `distribution` je Eintrag: Schon gesetzte Verteilungen anderer Parameter bleiben, gleichnamige werden ersetzt. | – |

`passThrough`-Angaben sind keine Parameter: Sie zählen nicht zur Abdeckung, sind für Constraints
und berechnete Parameter unsichtbar und spielen beim Duplikatvergleich keine Rolle. Im Ergebnis
stehen sie vor den Parametern; in neu erzeugten Testfällen und wo die Vorlage den Namen nicht
enthält, ist der Wert `null`.

`generate()` wirft

- `IllegalArgumentException` bei ungültiger Konfiguration: Parameter ohne Wert, `n < 1`,
  unbekannter Parametername in Constraint, berechnetem Parameter oder Verteilung, doppelt oder
  zyklisch definierte berechnete Parameter, `passThrough`-Name, der auch Parameter ist,
  bevorzugter Wert, der kein Wert des Parameters ist;
- `IllegalStateException`, wenn ein berechneter Parameter beim Auswerten eine Ausnahme wirft oder
  eine Verteilung einen Wert liefert, der ihr nicht angeboten wurde.

Ein unerfüllbares Constraint-System ist kein Fehler: Das Ergebnis enthält dann keine neuen
Testfälle.

#### `Result`

Jeder Testfall ist eine unveränderliche `Map<String, Object>` in der Reihenfolge
`passThrough`-Angaben, generierte Parameter, berechnete Parameter.

| Methode | Inhalt |
|---|---|
| `rows()` | Alle Testfälle, unveränderlich: erst die unveränderten bereits getesteten, dann die vervollständigten (in übergebener Reihenfolge), dann die neu erzeugten. |
| `unchangedCount()` | Anzahl der bereits getesteten Testfälle, die vollständig und gültig waren. Ihre berechneten Parameter sind neu berechnet, nicht mehr vorhandene Parameter fehlen. |
| `changedCount()` | Anzahl der bereits getesteten Testfälle, deren Lücken gefüllt wurden. |
| `generatedCount()` | Anzahl der neu erzeugten Testfälle. |
| `droppedCount()` | Anzahl der bereits getesteten Testfälle, die nicht im Ergebnis stehen (Abschnitt 8). |

`Result` ist ein Record. Die drei Gruppen lassen sich über die Anzahlen aus `rows()` schneiden;
die neu erzeugten Testfälle sind die letzten `generatedCount()` Zeilen.

#### `Constraint`

`Constraint.of(parameters, predicate)`. Das Prädikat bekommt eine Map mit genau den genannten
Parametern (generiert oder berechnet) und liefert `false` für verbotene Kombinationen. Es wird erst
aufgerufen, wenn alle genannten Parameter belegt sind.

Das Prädikat **muss eine reine Funktion** sein: Ergebnisse werden zwischengespeichert, und die
Propagation ruft es für Kombinationen auf, die in keinem Testfall vorkommen. Die Parameterliste
muss vollständig sein (ein nicht genannter Parameter fehlt in der Map) und sollte minimal sein:
Sie bestimmt den Scope und damit die Kosten der Propagation (Abschnitt 5).

#### `Distribution`

Funktionales Interface `T choose(Map<T, Integer> frequencies)`. Die Map enthält die an dieser
Stelle möglichen Werte in Parameterreihenfolge, jeweils mit der Anzahl der **übrigen** Testfälle,
die den Wert enthalten; sie hat mindestens zwei Einträge und ist unveränderlich. Zurückzugeben ist
einer ihrer Schlüssel.

| Fabrikmethode | Wahl |
|---|---|
| `balanced()` | Der seltenste Wert, bei Gleichstand der erste in Parameterreihenfolge. |
| `preferred(value)` | `value`, wenn angeboten, sonst wie `balanced()`. |
| `none()` | Die Stelle wird nie gefragt; der Wert der Suche bleibt. |

### 3. Datenmodell

#### `Item`

Für jeden Wert jedes Parameters gibt es genau ein `Item`.

| Feld | Bedeutung |
|---|---|
| `id` | `"a<Parameterindex>v<Wertindex>"`, z. B. `a2v0`. Identität in allen Mengen und Schlüsseln. |
| `value` | Der Wert des Aufrufers. |
| `parameter`, `index` | Position des Parameters und Position des Werts im Parameter. |
| `weights` | Sortierschlüssel der letzten Gewichtung (Abschnitt 6). |
| `uses` | Anzahl registrierter Testfälle mit diesem Wert. Nur mit Constraints gepflegt. |
| `remaining` | Anzahl der n-stelligen Kombinationen mit diesem Wert, die weder abgedeckt noch als unmöglich bekannt sind. Bei 0 kann der Wert nichts mehr beitragen. Nur mit Constraints gepflegt. |

Gleiche Werte in der Werteliste eines Parameters ergeben getrennte Items mit eigener Abdeckung.
Bereits getestete Testfälle werden dem ersten passenden Item zugeordnet, und die Verteilung
bietet jeden Wert nur einmal an.

#### Zeilen und Schlüssel

- Eine **Zeile** ist ein `Item[]` oder eine `List<Item>` der Breite „Anzahl Parameter“; `null`
  bedeutet „noch offen“. Position = Parameterindex.
- Ein **Kombinationsschlüssel** ist eine `List<String>` von Item-Ids in Parameterreihenfolge.
  Schlüssel der Länge n stehen für die abzudeckenden Kombinationen, der Schlüssel über die volle
  Breite identifiziert einen Testfall (Duplikaterkennung).

#### `PairsStorage` und `Node`

`combs.get(k - 1)` enthält alle abgedeckten Kombinationen der Größe k (1 ≤ k ≤ n) als Schlüssel;
`size()` ist die Anzahl der Größe n. `addSequence(row)` trägt alle k-Teilmengen einer Zeile ein.
`forEachCombination` zählt k-Teilmengen in der lexikografischen Reihenfolge von Pythons
`itertools.combinations` auf.

Je Item-Id führt ein `Node` die Statistik aus allpairspy: `counter` (wie oft die Id in einer
eingetragenen Kombination vorkam) sowie `in`/`out` (Ids, die in einer Kombination vor bzw. nach
ihr standen). Diese Werte gehen nur in die Gewichtung ein.

#### Zustand je Klasse

`AllPairs` hält nur, was zur Abdeckung und zum Ablauf gehört; alles andere liegt in den
Hilfsobjekten. `itemMatrix`, `pairs` und `impossible` werden per Referenz geteilt.

| Klasse | Feld | Inhalt |
|---|---|---|
| `AllPairs` | `itemMatrix` | Je Parameter die Items in angegebener Reihenfolge (unveränderlich). |
| | `itemsById` | Item zu jeder Id. |
| | `pairs` | Der `PairsStorage`. |
| | `impossible` | Schlüssel der n-stelligen Kombinationen, die als ausgeschlossen bekannt sind. |
| | `maxUniquePairsExpected` | Anzahl aller n-stelligen Kombinationen ohne Constraints. |
| | `spreadSpentValues` | `true` genau dann, wenn es Constraints gibt; schaltet `uses`/`remaining` und das zugehörige Gewicht ein. |
| | `registeredRows` | Alle Testfälle der Suite in Registrierungsreihenfolge. |
| | `pendingRows`, `previousRowIds` | Lückenhafte bereits getestete Testfälle bzw. Schlüssel der schon übernommenen. |
| | `completion` | Cursor der Vervollständigungsphase; `null` während der gierigen Phase. |
| | `unchanged`, `droppedCount` | Unverändert übernommene Zeilen und Zähler der entfallenen. |
| `Parameters` | `names`, `index` | Name ↔ Index der generierten Parameter. |
| | `computed`, `computedByName` | Berechnete Parameter in Ausgabereihenfolge bzw. nach Name. |
| | `computedScopes` | Je berechnetem Parameter die Indizes der generierten Parameter, von denen er abhängt. |
| | `passThrough` | Namen der übernommenen Angaben. |
| `ConstraintNetwork` | `scopes[c]` | Indizes der generierten Parameter, von denen Constraint c direkt oder über berechnete Parameter abhängt, aufsteigend. |
| | `constraintsOfParameter[i]` | Indizes der Constraints, in deren Scope Parameter i liegt. |
| | `results[c]` | Cache: Items des Scopes → Ergebnis. |
| | `component[i]` | Kennung der Zusammenhangskomponente von Parameter i im Constraint-Graphen. Parameter verschiedener Komponenten können einander nicht beeinflussen. |
| | `baseDomains[i]` | `BitSet` der Wertindizes, die nach der anfänglichen Propagation möglich sind. |
| | `unsatisfiable` | Die Constraints schließen jeden Testfall aus. |
| | `scratchRow` | Hilfszeile für die Auswertung während der Propagation; außerhalb davon überall `null`. |
| `Weighting` | `workingItemMatrix` | Kopie der `itemMatrix`, vor jeder Wahl neu sortiert, das beste Item zuerst. Die Reihenfolge bleibt zwischen den Wahlen erhalten und wirkt über die stabile Sortierung als letzter Tie-Breaker. |
| `Distributor` | `distributions` | Je Parameter die Verteilung. |

### 4. Initialisierung

Der Konstruktor `AllPairs(AllPairsBuilder)` arbeitet in dieser Reihenfolge:

1. **`checkParameters`**: `n ≥ 1`, jeder Parameter hat mindestens einen Wert.
2. **`new Parameters(…)`**: Namen und Indizes der generierten Parameter; prüft berechnete Parameter
   auf doppelte Namen (auch gegenüber generierten) und `passThrough`-Namen auf Kollisionen.
   `resolveScope` löst je berechnetem Parameter rekursiv die Menge der generierten Parameter auf,
   von denen er abhängt; der Aufrufpfad dient der Zykluserkennung.
3. **`createItems`**: legt die Items an und füllt `itemMatrix`.
4. **Zählwerte**: Mit den Wertanzahlen s₁ … sₘ ist `maxUniquePairsExpected` das elementarsymmetrische
   Polynom eₙ(s₁, …, sₘ), also die Summe der Produkte über alle Auswahlen von n Parametern.
   `Item.remaining` startet mit eₙ₋₁ über die übrigen Parameter. Beides berechnet
   `sumOfProducts` per dynamischer Programmierung in O(m·n).
5. **`new ConstraintNetwork(…)`**: bestimmt je Constraint den Scope (`scopeOf`; berechnete Parameter
   werden über `Parameters.scopeOf` durch ihre generierten Eingaben ersetzt) und daraus
   `constraintsOfParameter`. Alle Parameter eines Scopes bekommen dieselbe Komponentenkennung
   (`mergeComponents`, einfaches Umetikettieren). Propagiert wird hier noch nicht.
6. **`new Weighting(…)`**: kopiert die `itemMatrix` als Arbeitsmatrix.
7. **`new Distributor(…)`**: `balanced()` für alle, dann die benannten Verteilungen; prüft
   Parameternamen und bevorzugte Werte.
8. **`network.propagateInitially()`**: setzt `baseDomains` auf alle Werte und propagiert alle
   Constraints einmal. Constraints mit leerem Scope (nur konstante berechnete Parameter) werden
   direkt ausgewertet. Bleibt ein Parameter ohne Wert oder ist ein konstanter Constraint falsch,
   gilt `unsatisfiable`. Der Schritt steht bewusst hinter Schritt 7, damit Konfigurationsfehler
   gemeldet werden, bevor ein Prädikat des Aufrufers läuft.
9. **`findImpossibleCombinations`** (nur mit Constraints): durchläuft mit einem `CombinationCursor`
   alle n-stelligen Kombinationen, die mindestens einen Parameter mit Constraint enthalten, und
   markiert jene als unmöglich, für die `domainsFor` eine leere Domäne ergibt. Das erfasst nur,
   was die Propagation allein erkennt; tiefer liegende Unmöglichkeit findet erst die
   Vervollständigungsphase.
10. **`addPreviouslyTested`** für jede übergebene Zeile (Abschnitt 8).

`markImpossible` verringert `remaining` aller beteiligten Items, genauso wie `register` es für neu
abgedeckte Kombinationen tut. Die Abbruchbedingung lautet dadurch einheitlich

```
pairs.size() + impossible.size() >= maxUniquePairsExpected      (isEverythingCovered)
```

### 5. Constraint-Propagation

Alles in diesem Abschnitt liegt in `ConstraintNetwork`. Die Propagation stellt verallgemeinerte Kantenkonsistenz (GAC) durch Aufzählen her. Eine
**Domäne** ist ein `BitSet` der noch möglichen Wertindizes eines Parameters; ein Domänensatz ist
ein `BitSet[]` über alle Parameter.

#### `propagate(domains, queue, queued)`

Arbeitsschlange von Constraint-Indizes (`queued` verhindert Doppeleinträge). Für jeden Constraint c:

1. Produkt der Domänengrößen seines Scopes bilden. Ist der Scope leer oder das Produkt größer als
   `MAX_SUPPORT_CHECKS` (4096), wird c übersprungen. Er greift später, sobald genügend seiner
   Parameter eingeschränkt sind.
2. Alle Wertekombinationen des Scopes aufzählen (Zähler `at[]` wie ein Kilometerzähler), jeweils
   in `scratchRow` eintragen und `satisfies` aufrufen. Werte, die in einer erfüllenden Kombination
   vorkommen, werden je Scope-Position in `supported[j]` vermerkt. `scratchRow` wird im
   `finally` wieder geleert.
3. Hat eine Position weniger unterstützte als vorhandene Werte, wird die Domäne durch
   `supported[j]` **ersetzt** (nicht verändert) und alle anderen Constraints dieses Parameters
   werden eingereiht. Ist `supported[j]` leer, ist das Ergebnis `false` (Sackgasse).

Weil Domänen ersetzt und nie in place verändert werden, dürfen Domänensätze `BitSet`-Objekte
teilen; trotzdem kopiert `copyOf` tief, da `fix` in place arbeitet.

#### `satisfies(row, c)`

- Ist ein Parameter des Scopes in `row` noch `null`, ist das Ergebnis `true` (noch nicht
  entscheidbar).
- Sonst Cache-Abfrage mit den Items des Scopes als Schlüssel. Bei Fehltreffer wird die Map für
  das Prädikat aufgebaut (`Parameters.valueOf` je genanntem Namen) und das Ergebnis gespeichert, solange der
  Cache des Constraints weniger als `MAX_CACHED_RESULTS` (200 000) Einträge hat.

`Parameters.valueOf(name, row)` liefert für generierte Parameter den Wert aus der Zeile und berechnet
berechnete Parameter rekursiv aus ihren Eingaben. Berechnete Werte werden nicht eigens gecacht;
abgefedert wird das durch den Constraint-Cache. Eine `RuntimeException` der Berechnung wird als
`IllegalStateException` mit Name und Eingaben weitergegeben.

#### Einstiegspunkte

| Methode | Zweck |
|---|---|
| `fix(domains, item, queue, queued)` | Reduziert die Domäne des Parameters auf `item` und reiht dessen Constraints ein; `false`, wenn `item` nicht mehr in der Domäne ist. |
| `assign(domains, item)` | `fix` + `propagate` auf einem vom Aufrufer kopierten Domänensatz; benutzt die Suche für jede Wahl. |
| `satisfiesConstraintsOf(i, row)` | Prüft an einer vollständigen Zeile alle Constraints von Parameter i, ohne Propagation; benutzt die Verteilung. |
| `isEmpty()`, `isConstrained(i)`, `areConnected(i, j)`, `isNarrowed(i, domain)` | Abfragen für Ablaufsteuerung und Suche: keine Constraints, Parameter hat Constraints, gleiche Komponente, Domäne kleiner als die Basisdomäne. |
| `domainsFor(pinned)` | Kopie von `baseDomains`, alle gesetzten Items fixiert, propagiert; `null` bei Sackgasse oder `unsatisfiable`. Ohne Constraints wird `baseDomains` selbst zurückgegeben, das Ergebnis darf also nicht verändert werden. |

Für eine vollständig belegte Zeile ist `domainsFor` eine exakte Gültigkeitsprüfung: Jede
Scope-Domäne hat Größe 1, kein Constraint wird übersprungen.

### 6. Suche nach einem Testfall

`AllPairs.search(pinned)` berechnet `network.domainsFor(pinned)` und startet damit eine `RowSearch`. Positionen, die
in `pinned` gesetzt sind, bleiben fest; die übrigen werden gefüllt. Ergebnis ist die Zeile als
`Arrays.asList`-Liste (Werte ersetzbar, das nutzt die Verteilung) oder `null`, wenn kein Testfall
die Constraints erfüllt.

#### `RowSearch`

Iteratives Backtracking mit einem Stapel paralleler Arrays, Index = Suchtiefe:

| Array | Inhalt |
|---|---|
| `variable[d]` | Der in Tiefe d gewählte Parameter. |
| `candidates[d]` | Seine Kandidaten in Probierreihenfolge. |
| `position[d]` | Index des gerade probierten Kandidaten. |
| `before[d]` | Der Domänensatz vor jeder Wahl in dieser Tiefe. |

Schleife in `run()`:

- **`open(d)`** (beim Vorwärtsgehen): wählt den Parameter, gewichtet seine Items neu
  (`Weighting.sort`), übernimmt sie als Kandidaten (mit Constraints nur jene in der aktuellen
  Domäne) und merkt sich den Domänensatz.
- **`place(d)`**: probiert Kandidaten ab `position[d]`. `accepts` kopiert `before[d]`, ruft
  `assign` und übernimmt bei Erfolg den verengten Domänensatz. Ohne Constraints wird jeder
  Kandidat sofort angenommen, die Suche ist dann ein einziger Durchlauf ohne Backtracking.
- **`backtrack(d)`** (kein Kandidat passt): Rücksprung zur letzten Tiefe, deren Parameter in
  derselben Komponente liegt wie der steckengebliebene (`areConnected`). Alle Wahlen dazwischen werden
  zurückgenommen, denn sie können die Sackgasse nicht verursacht haben. Dort geht es mit dem
  nächsten Kandidaten weiter. Gibt es keine solche Tiefe, ist das Ergebnis `null`.

#### Parameterreihenfolge (`nextParameter`)

Grundsätzlich wird in Parameterreihenfolge gefüllt (wie allpairspy). Ausnahme: Gibt es offene
Parameter, deren aktuelle Domäne kleiner ist als ihre Basisdomäne, kommt der mit den wenigsten
möglichen Werten zuerst (bei Gleichstand der vordere). Dort zeigt sich eine Sackgasse am
frühesten.

#### Gewichtung (`Weighting.sort`)

Für jedes Item des Parameters wird ein `int[]` gebildet; sortiert wird aufsteigend und
lexikografisch (`Arrays.compare`), der kleinste Schlüssel ist der beste Kandidat. `newCombs[k]` ist
die Anzahl der noch nicht abgedeckten (k+1)-stelligen Kombinationen der bisherigen Zeile samt
Kandidat; bei Größe n zählen als unmöglich bekannte Kombinationen nicht mit.

| Rang | Komponente | Wirkung |
|---|---|---|
| 1 | `-newCombs[n-1]` | Meiste neue n-Kombinationen zuerst. |
| 2 | `remaining > 0 ? -1 : uses` | Nur mit Constraints: Werte, die noch beitragen können, zuerst; unter den übrigen der am seltensten verwendete. |
| 3 | `out.size()` | Wenige ausgehende Verbindungen zuerst. |
| 4 | `newCombs[n-2]` … `newCombs[0]` | Wenige neue kleinere Kombinationen zuerst. |
| 5 | `-counter` | Häufiger verwendete Knoten zuerst. |
| 6 | `-in.size()` | Viele eingehende Verbindungen zuerst. |

Die Ränge 1 und 3 bis 6 stammen unverändert aus allpairspy. `List.sort` ist stabil wie Pythons
`list.sort`; bei gleichen Schlüsseln bleibt die Reihenfolge der vorigen Sortierung. Beides ist
Voraussetzung für die Parität (Abschnitt 12).

Rang 2 ist der Grund für `spreadSpentValues`: Ohne ihn wiederholt die Suche bei „verbrauchten“
Werten immer denselben, was mit Constraints die Vervollständigungsphase aufbläht. Ohne Constraints
bleibt er aus, damit die Reihenfolge der von allpairspy entspricht.

### 7. Erzeugen der Testsuite

`run()` ruft `nextGenerated()` auf, bis es `null` liefert. Zwei Phasen:

**Gierige Phase** (`completion == null`), entspricht allpairspy:

1. Ist alles abgedeckt, Ende.
2. `search` mit leerer Zeile. `null` bedeutet, dass die Constraints keinen Testfall zulassen: Ende.
3. Deckt die Zeile mindestens eine neue n-Kombination ab, wird sie registriert und geliefert.
4. Andernfalls ist die gierige Suche erschöpft; der Wechsel in die Vervollständigungsphase ist
   endgültig. allpairspy hört an dieser Stelle auf.

**Vervollständigungsphase**: Ein `CombinationCursor` durchläuft alle n-stelligen Kombinationen.
Für jede, die weder abgedeckt noch als unmöglich bekannt ist, wird `search` mit genau diesen n
fixierten Items aufgerufen:

- Ergebnis `null`: Die Kombination ist durch die Constraints ausgeschlossen, `markImpossible`.
- Sonst wird die Zeile registriert und geliefert. Die übrigen Positionen füllt die Gewichtung, die
  Zeile deckt also meist weitere fehlende Kombinationen mit ab.

Weil die Suche vollständig ist (Backtracking über alle Kandidaten), gilt am Ende: Jede
n-Kombination ist entweder abgedeckt oder nachweislich unmöglich.

`CombinationCursor` hält die aktuelle Parameterauswahl (`params`, aufsteigend) und je Parameter
einen Wertindex (`values`). `advance()` zählt erst die Werte weiter (letzter Parameter am
schnellsten), dann die Parameterauswahl in lexikografischer Reihenfolge. `next()` liefert eine
Zeile, in der nur die n Positionen gesetzt sind.

**`register(row)`** macht eine Zeile zum Teil der Suite: Mit Constraints werden für jede neu
abgedeckte n-Kombination die `remaining`-Zähler und je Item `uses` fortgeschrieben; danach
`pairs.addSequence(row)` und Eintrag in `registeredRows`.

### 8. Bereits getestete Testfälle

`addPreviouslyTested(row)` (im Konstruktor, in übergebener Reihenfolge):

1. `null` → entfällt.
2. Je aktuellem Parameter: Enthält die Zeile den Namen und ist der Wert (`Objects.equals`) einer
   der aktuellen Werte, wird das Item fixiert. Unbekannte Namen, berechnete Parameter und nicht
   mehr vorhandene Werte werden ignoriert.
3. Nichts fixiert → entfällt.
4. Lücken vorhanden → als `PendingRow` zurückgestellt.
5. Vollständig: `domainsFor == null` (Constraint verletzt) oder Schlüssel schon bekannt
   (Duplikat) → entfällt; sonst `register` und Aufnahme in `unchanged`.

Die lückenhaften Zeilen bearbeitet erst `run()`, nachdem **alle** vollständigen registriert sind.
So werden die Lücken mit Werten gefüllt, die die gesamte übernommene Suite ergänzen. Je
`PendingRow`:

- `search(pinned)` ergibt `null` (nicht ohne Constraint-Verletzung zu vervollständigen) → entfällt.
- Vervollständigte Zeile gleicht einer schon übernommenen → entfällt.
- Sonst `register`; die Zeile zählt als geändert.

Entfallene Testfälle werden nur gezählt (`droppedCount`); der Grund wird nicht festgehalten.

Duplikate werden nur unter bereits getesteten Testfällen gemeldet. Neu erzeugte Testfälle können
keine Duplikate sein, weil jeder mindestens eine neue Kombination abdeckt.

Das Füllen der Lücken benutzt dieselbe Suche und Gewichtung wie die Erzeugung. Es werden also die
Werte gewählt, die die meisten neuen Kombinationen abdecken.

### 9. Verteilung

`Distributor.distribute(openRows, allRows)` läuft nach der Erzeugung und ändert weder die Abdeckung noch die Anzahl der
Testfälle. Ein `OpenRow` verweist auf die Zeile und markiert in `chosen`, welche Positionen der
Generator gewählt hat: bei neu erzeugten Testfällen alle, bei vervollständigten nur die Lücken.
Unveränderte Testfälle sind nicht dabei. Haben alle Parameter `Distribution.none()`, passiert
nichts.

Buchführung über alle registrierten Zeilen:

- `coverage`: je n-Kombination die Anzahl der Zeilen, die sie abdecken,
- `rowIds`: Schlüssel aller Zeilen,
- `uses[i][v]`: Anzahl der Zeilen mit Wert v von Parameter i.

`redistribute(row, i, …)` für eine gewählte Position:

1. **Frei?** Die Position ist frei, wenn jede n-Kombination der Zeile, die Position i enthält, von
   mindestens zwei Zeilen abgedeckt wird (`forEachCombinationWith`). Sonst bleibt der Wert.
2. **Kandidaten**: der aktuelle Wert sowie jeder andere Wert des Parameters, mit dem die Zeile
   kein Duplikat wird und alle Constraints des Parameters erfüllt. Geprüft wird direkt mit
   `satisfiesConstraintsOf` an der vollständigen Zeile, ohne Propagation.
3. Weniger als zwei Kandidaten → keine Änderung.
4. Die Verteilung wird mit den Häufigkeiten gefragt; für den aktuellen Wert zählt die eigene Zeile
   nicht mit. Ein nicht angebotener Rückgabewert führt zu `IllegalStateException`.
5. Bei einem Wechsel werden `coverage`, `rowIds` und `uses` nachgeführt und das Item in der Zeile
   ersetzt.

Ein Wechsel kann andere Stellen frei machen oder binden. Deshalb wird die Suite wiederholt
durchlaufen, bis sich nichts mehr ändert, höchstens `MAX_PASSES` (8) Mal. Die Grenze
schützt vor Verteilungen, die nie zur Ruhe kommen.

`PairsStorage`, `uses` und `remaining` der Items werden hier nicht mehr nachgeführt; sie werden
nach der Erzeugung nicht mehr gebraucht.

### 10. Berechnete Parameter und bedingte Werte

#### `Computed`

Eine Definition besteht aus geordneten Fällen (`Case`: Eingaben, Bedingung, Funktion) und einem
optionalen „sonst“. `apply` wertet die Fälle der Reihe nach aus; die erste zutreffende Bedingung
bestimmt den Wert, sonst das „sonst“, sonst `null`. Jede Bedingung und Funktion sieht nur die
Eingaben ihres Falls. `inputs()` ist die Vereinigung aller Eingaben.

- `Computed.of(name, inputs, function)` erzeugt eine Definition, die nur aus einem „sonst“ besteht.
- `Computed.builder(name).when(…).otherwise(…).build()` für Fallunterscheidungen.
- `merge(other)`: erst die Fälle dieser Definition, dann die von `other`; das „sonst“ dieser
  Definition, und nur wenn sie keines hat, das von `other`. Ein „sonst“ verdeckt also nie einen
  Fall der anderen Definition. Widersprüche zwischen beiden werden nicht geprüft; diese Definition
  gewinnt.

Berechnete Parameter zählen nicht zur Abdeckung. Sie werden während der Suche nur für Constraints
ausgewertet und in `Parameters.toRow` für die Ausgabe. Die Funktionen müssen rein sein.

#### `ConditionalValues`

Für den Generator gibt es keine bedingten Werte. Eine Definition wird vom Aufrufer in zwei Teile
übersetzt, die beide übergeben werden müssen:

```java
parameters.put("bar", bar.values());
constraints.add(bar.constraint());
```

- `values()`: Vereinigung der Werte aller Zweige in Reihenfolge des ersten Auftretens, dazu die
  `otherwise`-Werte oder, ohne `otherwise`, am Ende `null`.
- `constraint()`: Scope ist der Parameter selbst plus alle Parameter der Bedingungen. Erlaubt ist
  ein Wert, wenn er zu einem zutreffenden Zweig gehört. Trifft kein Zweig zu, gelten die
  `otherwise`-Werte bzw. genau `null`.
- `merge(other)`: Zweige beider Definitionen; `otherwise`-Werte vereinigt. Bis auf die Reihenfolge
  von `values()` ist das Ergebnis kommutativ.

Abdeckung, Verteilung und bereits getestete Testfälle arbeiten dadurch mit den echten Werten. Der
Preis ist ein Constraint mit möglicherweise großem Scope.

### 11. Ausdrücke (`allpairs.jexl`)

`Expressions` übersetzt Text in `Constraint`, `Computed` und `ConditionalValues`. Die verwendeten
Parameter (Scope bzw. Eingaben) werden dem Ausdruck über `JexlScript.getVariables()` entnommen;
von `a.b` zählt nur `a`.

| Methode | Ergebnis |
|---|---|
| `constraint(expr)` | Constraint; `ExpressionException`, wenn der Ausdruck keinen Parameter verwendet. |
| `computed(name, expr)` | Berechneter Parameter. |
| `computed(name, List<When<String>>)` | Fallunterscheidung; `When(condition, then)` mit Ausdrücken. |
| `conditionalValues(name, List<When<List<?>>>)` | Bedingte Werte; `then` ist die Werteliste. |

Ein `When` mit `null` oder leerer Bedingung ist das „sonst“ und nur als letzte Zeile erlaubt
(`IllegalArgumentException`).

#### Engine

Der Standardkonstruktor baut die Engine mit `strict(true)`, `silent(false)`, `safe(false)`,
Skript-Cache 1024, den Berechtigungen `JexlPermissions.RESTRICTED` plus `java.time.*` und
`allpairs.jexl.*`. `DateFunctions` ist als Standard-Namensraum (Schlüssel `null`) registriert;
seine Methoden `date`, `days`, `months` und `years` sind deshalb ohne Präfix aufrufbar. Folgen:

- Unbekannte Namen oder Methoden, `null` in einer Rechnung und Division durch null sind Fehler,
  kein stilles `false`.
- Ausdrücke können nur Methoden von Zeichenketten, Zahlen, Listen und `java.time`-Typen aufrufen.
- Bedingungen und Constraints müssen `Boolean` liefern, sonst `ExpressionException`.

`ExpressionException` erweitert `IllegalArgumentException` und nennt den Ausdruck, bei
Auswertungsfehlern auch die Werte. Sie entsteht beim Übersetzen (Syntax) oder erst während
`generate()` (Auswertung). `Expressions(JexlEngine)` nimmt eine eigene Engine entgegen.

#### Namen mit Umlauten

JEXL erlaubt in Bezeichnern nur ASCII. `encode` ersetzt deshalb außerhalb von Zeichenketten-Literalen
jeden Buchstaben oder jede Ziffer oberhalb von U+007F durch `$` plus vierstelligen Hexwert
(`größe` → `gr$00f6$00dfe`); `decode` kehrt das für die gemeldeten Variablennamen um. Beim
Auswerten werden die Schlüssel des Kontexts ebenso kodiert. Parameternamen müssen aus Buchstaben,
Ziffern und `_` bestehen und dürfen nicht mit einer Ziffer beginnen.

#### Syntax

Die Schreibweisen mit Beispielen und die Stolpersteine stehen in
[Ausdrücke schreiben](#ausdrücke-schreiben). Darüber hinaus gilt:

- Listen-Literale `[1, 2, 3]`; `true`, `false`.
- JEXL versteht neben `&&`, `||`, `!` auch `and`, `or`, `not`. Dokumentation und Tests verwenden
  durchgehend die Symbolform.
- `s =~ 'a.*z'` prüft eine Zeichenkette gegen einen regulären Ausdruck; `size(s)` und
  `empty(x)` sind eingebaut.
- Methoden der Werte sind aufrufbar, z. B. `s.contains('b')`, `s.substring(0, 2)`,
  `start.getYear()`.
- `date(2026, 3, 15)` ist die dreistellige Form von `date('2026-03-15')`.
- `months` und `years` rechnen mit `ChronoUnit.MONTHS`/`YEARS.between`, zählen also nur volle
  Einheiten.
- `^` ist das bitweise exklusive Oder, keine Potenz.

### 12. Parität mit allpairspy

Ohne Constraints und mit `Distribution.none()` für alle Parameter beginnen die neu erzeugten Testfälle mit genau
den Testfällen von allpairspy 2.5.1, in derselben Reihenfolge. Für n = 2 sind es genau dieselben;
für n > 2 folgen weitere, wo allpairspy vor vollständiger Abdeckung aufhört.

Das hängt an diesen Stellen, die deshalb nicht „aufgeräumt“ werden dürfen:

- Reihenfolge der Kombinationen in `PairsStorage.forEachCombination` (= `itertools.combinations`),
- `Node`-Buchführung in `PairsStorage.addCombination`, einschließlich der Sonderbehandlung von
  Einer-Kombinationen (ein neuer Knoten wird angelegt, ohne `counter` zu erhöhen),
- Gewichtsvektor und stabile Sortierung in `Weighting.sort`,
- `workingItemMatrix` behält ihre Sortierung zwischen den Wahlen,
- Füllen in Parameterreihenfolge, solange keine Domäne eingeschränkt ist.

Abweichungen vom Original sind alle an Bedingungen geknüpft: Rang 2 der Gewichtung und die
Propagation nur mit Constraints, die Vervollständigungsphase erst nach dem Ende der gierigen
Phase, die Verteilung nur ohne `none()`.

### 13. Grenzwerte und Komplexität

| Konstante | Wert | Bedeutung |
|---|---|---|
| `ConstraintNetwork.MAX_SUPPORT_CHECKS` | 4096 | Größtes Produkt von Domänengrößen, bis zu dem ein Constraint zum Streichen herangezogen wird. |
| `ConstraintNetwork.MAX_CACHED_RESULTS` | 200 000 | Cache-Einträge je Constraint; danach wird weiter ausgewertet, aber nicht mehr gespeichert. |
| `Distributor.MAX_PASSES` | 8 | Durchläufe der Verteilung. |

- **Speicher**: `PairsStorage` hält jede abgedeckte Kombination der Größen 1 bis n als
  `List<String>`; das wächst mit eₙ der Wertanzahlen.
- **Gewichtung**: Je Wahl werden für jeden Kandidaten alle k-Teilmengen (k ≤ n) der bisherigen
  Zeile aufgezählt. Für n = 2 ist das je Kandidat linear in der Zeilenbreite.
- **Propagation**: Je Constraint höchstens 4096 Auswertungen pro Durchgang, in der Regel aus dem
  Cache. Constraints mit großem Scope und großen Domänen wirken erst spät; das ist der Grund,
  Scopes klein zu halten.
- **Initialisierung mit Constraints**: `findImpossibleCombinations` ruft `domainsFor` für jede
  n-Kombination mit einem eingeschränkten Parameter auf.
- **Suche**: Im schlimmsten Fall exponentiell. Propagation, Wahl des engsten Parameters und der
  Rücksprung über Komponenten halten das praktisch klein, garantieren aber nichts.

### 14. Tests

`mvn test` führt 232 Tests aus.

| Klasse | Inhalt |
|---|---|
| `ParityTest` | Vergleich mit allpairspy anhand von `src/test/resources/parity_fixtures.txt` und vollständige Prüfung der Abdeckung je Fall. |
| `AllPairsTest` | Abdeckung, Constraints, bereits getestete Testfälle, `passThrough`, Verteilung, Fehlerfälle. |
| `ComputedAndConditionalTest` | Berechnete Parameter und bedingte Werte. |
| `MergeTest` | `merge` von `Values`, `Computed`, `ConditionalValues`. |
| `jexl/ExpressionsTest` | Syntax, Fehlerfälle, Stolpersteine. |
| `Coverage` | Testhilfe: zählt durch vollständiges Durchprobieren die erlaubten und die abgedeckten Kombinationen. |

Die Fixtures erzeugt `scripts/gen_fixtures.py` mit dem Original-allpairspy. Nach einer Änderung an
Gewichtung, Sortierung oder `PairsStorage` ist `ParityTest` der maßgebliche Test.
