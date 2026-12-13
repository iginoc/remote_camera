# Remote Camera & Lego Recognition (Android)

Un'applicazione Android avanzata sviluppata in Kotlin che trasforma più smartphone in un sistema di telecamera remota collaborativa, fusione foto **Focus Stacking**, controllo web da browser e riconoscimento intelligente di mattoncini **Lego**, basata su architettura **Master/Slave** tramite Wi-Fi (Network Service Discovery / Socket TCP).

---

## 🚀 Caratteristiche Principali

### 1. Menu Modalità di Scatto dal Basso (BottomSheet)
- Premendo il pulsante fotocamera rosso principale, compare un menu animato dal basso verso l'alto (**BottomSheetDialog**) con interfaccia moderna:
  - 📸 **Scatto Singolo**: Scatta una singola foto ad alta risoluzione.
  - 🔍 **Focus Stacking (10 Foto)**: Scatta 10 foto sequenziali a diverse distanze di messa a fuoco e le fonde in un unico scatto ad altissima nitidezza.
  - 🧩 **Riconosci Mattoncino Lego**: Scatta una foto ed elabora il riconoscimento del pezzo Lego via API Brickognize & Rebrickable.

### 2. Architettura Multi-Dispositivo (Master / Slave & Controllo Web)
- **Master (Fotocamera)**: Condivide il flusso video in tempo reale, gestisce i controlli avanzati della fotocamera, esegue scatti ad alta risoluzione e ospita il Server Web integrato.
- **Slave (Telecomando / Controllo)**: Visualizza il live streaming dal Master, invia comandi remoti e gestisce le palette di disegno/editing.
- **Riconoscimento Automatico (NSD)**: Scoperta automatica dei dispositivi connessi sulla stessa rete Wi-Fi tramite Network Service Discovery (mDNS) e connessione TCP socket diretta.
- **Server Web HTTP Integrato (`http://IP_MASTER:8080`)**:
  - Permette di controllare la fotocamera da qualsiasi browser desktop o smartphone connesso alla rete locale.
  - Streaming live dell'anteprima (`/frame`).
  - Scatto foto singola, avvio **Focus Stacking (10 foto)**, regolazione zoom, messa a fuoco manuale/AF, cambio risoluzione e riconoscimento Lego.
  - **Galleria Web Interattiva con Schermo Intero & Tag EXIF**:
    - Scorrimento di tutte le foto scattate nella sessione.
    - Cliccando su una foto, si apre il visualizzatore full screen con tasti per scaricare l'immagine e navigare tra le foto.
    - **Scheda Dettagli EXIF Affiancata**: Mostra sulla destra dell'immagine ingrandita tutte le caratteristiche tecniche (Modello fotocamera, Risoluzione, Zoom, Messa a Fuoco, Timestamp, Dimensione file e Tag EXIF).

### 3. Focus Stacking (Fusione 10 Foto Sequenziali)
- Cattura 10 foto in sequenza variando la messa a fuoco dall'0% al 100%.
- Algoritmo di **Focus Stacking** basato su analisi della nitidezza (Laplaciano sui blocchi) per unire le porzioni a fuoco di ogni scatto e produrre una singola foto nitida su tutti i piani.

### 4. Tagging EXIF Automatico
- Inserimento automatico dei metadati EXIF nei file JPEG scattati:
  - **Produttore e Modello Dispositivo** (`TAG_MAKE`, `TAG_MODEL`)
  - **Data e Ora** (`TAG_DATETIME`)
  - **Software e Descrizione** (`TAG_SOFTWARE`, `TAG_IMAGE_DESCRIPTION`)
  - **Dettagli Avanzati nel Commento Utente** (`TAG_USER_COMMENT` JSON): Modalità di scatto, livello di risoluzione, zoom, impostazioni di messa a fuoco.

### 5. Riconoscimento Intelligente Lego (`Brickognize` & `Rebrickable`)
- Scatta una foto a un mattoncino Lego direttamente dal menu dell'app o dal pannello web.
- Utilizza le API di **Brickognize** (`https://api.brickognize.com/`) per identificare il pezzo.
- Interroga il database ufficiale **Rebrickable** per estrarre informazioni dettagliate:
  - Nome del pezzo
  - Codice Parte (`part_num`)
  - Categoria e ID Categoria (`part_cat_id`)
  - Anno di produzione
  - Percentuale di affidabilità del riconoscimento
- Mostra un pratico popup con confronto visivo affiancato (Foto scattata vs Immagine ufficiale del database).

### 6. Controlli Avanzati della Fotocamera
- **Autofocus (AF)** e focus manuale tramite slider dedicato.
- **Selettore di Risoluzione**: Scegli tra *Bassa (HD)*, *Media (Full HD)*, *Alta (Massima)* e *RAW*.
- **Slider dello Zoom**: Regolazione fluida dello zoom ottico/digitale supportato dal sensore.

### 7. Modifica Foto e Palette Cromatiche Multiple
- Disegna direttamente sulle foto catturate o caricate dalla galleria con spessore del pennello regolabile.
- **3 Palette di Colori Dedicate**:
  1. *Palette Strumenti* (Dimensioni e spessore pennello)
  2. *Palette Colori Base* (12 colori principali)
  3. *Palette Color Scheme & Sfumature* (Slider HSL per tonalità, saturazione e luminosità, sfumature generate e armonie cromatiche).

---

## 🛠️ Tecnologie Utilizzate
- **Linguaggio**: Kotlin
- **Framework UI**: Android Views, Material Design, Layouts Adattivi
- **Librerie Jetpack**: CameraX (`camera2`, `lifecycle`, `view`), Core KTX, Appcompat, ConstraintLayout, Material Components (`BottomSheetDialog`)
- **Networking & Web**: ServerSocket HTTP integrato, Socket TCP asincroni (`java.net`), Network Service Discovery (NSD), HTTPURLConnection per chiamate REST alle API esterne (`Brickognize` e `Rebrickable`).
- **Metadati**: `android.media.ExifInterface` per lettura e scrittura tag EXIF.

---

## 📝 Configurazione ed Esecuzione
1. Clona il repository o apri il progetto in **Android Studio**.
2. Sincronizza le dipendenze Gradle (`Sync Project with Gradle Files`).
3. Installa l'app su uno o più dispositivi Android (`minSdk 29`).
4. Collega i dispositivi alla stessa rete Wi-Fi.
5. Avvia l'app:
   - Un dispositivo assumerà il ruolo di **Master** (inquadratura, scatto e Server Web su port 8080).
   - Gli altri dispositivi possono connettersi come **Slave** (telecomando) oppure puoi accedere via browser all'indirizzo `http://<IP_MASTER>:8080`.
