# Project Handoff: Remote Camera & Lego Recognition

Questo documento fornisce una panoramica completa dello stato attuale del progetto Android **Remote Camera & Lego Recognition**, utile per passaggi di consegne, continuazione dello sviluppo o pubblicazione.

---

## 🏗️ Architettura del Progetto

Il progetto è strutturato come un'applicazione Android nativa in Kotlin (`minSdk 29`, `targetSdk 36`) suddivisa in un unico modulo principale (`:app`).

### Componenti Principali (`com.igino.remote_camera`)
1. **`MainActivity.kt`**: Il cuore dell'applicazione. Gestisce:
   - Connettività di rete multi-dispositivo tramite **Network Service Discovery (NSD)** e Socket TCP asincroni.
   - Ruoli **Master** (dispositivo che gestisce la fotocamera fisica, streaming video, scatto foto ad alta risoluzione, focus stacking e controlli zoom/risoluzione) e **Slave** (dispositivo di controllo remoto).
   - Server Web HTTP integrato (`http://IP:8080`) sul Master per il controllo remoto e la galleria interattiva da qualsiasi browser web.
   - Menu Modalità di Scatto dal basso (**BottomSheetDialog**) all'azione del pulsante fotocamera rosso.
   - Integrazione con **CameraX** (`ImageAnalysis`, `ImageCapture`, `PreviewView`, controllo Zoom e Autofocus).
   - Algoritmo di **Focus Stacking (10 Foto)** con calcolo della nitidezza tramite filtro Laplaciano sui blocchi d'immagine.
   - Inserimento e lettura dei metadati **EXIF** (Modello camera, Risoluzione, Zoom, Messa a Fuoco, Timestamp, JSON User Comment).
   - Integrazione con le API di **Brickognize** (`https://api.brickognize.com/`) e **Rebrickable** per il riconoscimento dei mattoncini Lego (inclusi `part_cat_id` e nome della categoria).
   - Gestione delle palette cromatiche multiple (Strumenti, Colori base, Color Scheme & Sfumature HSL) e modalità di disegno/modifica foto (`DrawingView`).
2. **`DrawingView.kt`**: Vista personalizzata per disegnare sopra le foto catturate o caricate.
3. **`ColorSliderView.kt`**: Slider personalizzato con sfumature di colore per la selezione HSL.
4. **`dialog_capture_modes.xml`**: Layout per il menu di selezione modalità di scatto dal basso (BottomSheet) contenente Scatto Singolo, Focus Stacking e Riconoscimento Lego.
5. **`activity_main.xml`**: Layout principale dell'interfaccia utente (anteprima fotocamera, controlli AF, slider risoluzione e zoom, pulsanti d'azione rapidi).

---

## 🛠️ Ulteriori Modifiche e Correzioni Recenti

1. **Menu Modalità di Scatto dal Basso (BottomSheetDialog)**:
   - Premendo il pulsante fotocamera rosso principale, viene aperto un menu scorrevole dal basso verso l'alto (`BottomSheetDialog`).
   - Il menu racchiude e organizza tutte le modalità di scatto dell'app:
     - 📸 **Scatto Singolo**: Foto singola ad alta risoluzione.
     - 🔍 **Focus Stacking (10 Foto)**: Scatto sequenziale di 10 foto a diverse distanze di messa a fuoco con fusione automatica.
     - 🧩 **Riconosci Mattoncino Lego**: Scatto foto ed elaborazione del riconoscimento del pezzo Lego via API Brickognize/Rebrickable.

2. **Fusione Foto Focus Stacking (10 Scatti)**:
   - Aggiunta la funzione per scattare 10 foto sequenziali variando la messa a fuoco manuale da 0% a 100%.
   - Implementato l'algoritmo di fusione ad alta nitidezza (Focus Stacking) basato sul calcolo del Laplaciano per dividere l'immagine in blocchi e selezionare le sezioni più nitide da ciascuna foto.
   - Risolto un crash critico `Canvas: trying to use a recycled bitmap` ottimizzando la gestione del riciclo delle bitmap temporanee durante la fase di analisi.

3. **Server Web HTTP & Dashboard di Controllo su Porta 8080**:
   - Avvio automatico del Server HTTP integrato sul Master raggiungibile via Wi-Fi su `http://<IP_MASTER>:8080`.
   - Pannello web completo per la visione dell'anteprima in tempo reale (`/frame`), scatto singolo, avvio Focus Stacking, selettori zoom/risoluzione/AF, cambio fotocamera e riconoscimento Lego.
   - **Galleria Web e Visualizzatore Fullscreen con Tag EXIF**:
     - Visualizzazione a scorrimento delle foto scattate durante la sessione.
     - Apertura modale delle foto con pulsanti avanti/indietro, download e modalità schermo intero.
     - **Scheda Dettagli EXIF Affiancata**: Cliccando su una foto dalla galleria web, accanto all'immagine ingrandita (sulla destra) compare un pannello dedicato con tutte le caratteristiche della foto e i tag EXIF (Produttore, Modello Fotocamera, Risoluzione, Livello Risoluzione, Zoom, Messa a Fuoco, Timestamp, Dimensione File).

4. **Integrazione Metadati EXIF nelle Immagini**:
   - Durante il salvataggio di scatti singoli o di foto Focus Stacking, vengono scritti automaticamente i tag EXIF standard (`TAG_MAKE`, `TAG_MODEL`, `TAG_DATETIME`, `TAG_SOFTWARE`, `TAG_IMAGE_DESCRIPTION`) e un file JSON formattato nel `TAG_USER_COMMENT`.
   - Aggiunto l'endpoint `/api/photos/info?id=X` per consentire alla dashboard web di estrarre e mostrare istantaneamente tutte le informazioni EXIF.

---

## 📂 Struttura dei File Chiave
- `app/src/main/AndroidManifest.xml`: Configurazione permessi (Camera, Internet, Access Network State, ecc.).
- `app/src/main/java/com/igino/remote_camera/MainActivity.kt`: Logica principale, networking, server HTTP, EXIF e API Lego.
- `app/src/main/res/layout/activity_main.xml`: UI principale.
- `app/src/main/res/layout/dialog_capture_modes.xml`: Menu BottomSheet per la selezione della modalità di scatto.
- `README.md`: Documentazione pubblica del progetto.
- `HANDOFF.md`: Questo documento di passaggio consegne.
- `.gitignore`: Esclusione di file di build, cache e file locali dell'IDE.

---

## 🚀 Prossimi Passi Consigliati
- Aggiunta di test automatici unitari e di UI (Instrumentation tests).
- Eventuale persistenza locale (Room DB) dello storico dei mattoncini Lego riconosciuti.
- Ottimizzazione della gestione degli errori di rete in ambienti con Wi-Fi instabile.
