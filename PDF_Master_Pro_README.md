# PDF Master Pro 📄

**An all-in-one mobile PDF maker, document scanner and multilingual OCR
application for Android and iOS.**

PDF Master Pro is a Flutter-based, offline-first document application
inspired by the everyday scanning and PDF workflows found in tools such
as CamScanner and Adobe Acrobat. The goal is to make document scanning,
PDF creation, OCR and document management accessible on both flagship
and budget smartphones.

> **Project status:** Early development. Features marked as planned are
> not yet implemented.

## Table of Contents

-   [Project Overview](#-project-overview)
-   [Core Features](#-core-features)
-   [Low-End Device Compatibility](#-low-end-device-compatibility)
-   [Technology Stack](#-technology-stack)
-   [Architecture](#-architecture)
-   [Project Structure](#-project-structure)
-   [Getting Started](#-getting-started)
-   [OCR and Language Support](#-ocr-and-language-support)
-   [Privacy and Offline Processing](#-privacy-and-offline-processing)
-   [Development Roadmap](#-development-roadmap)
-   [Testing](#-testing)
-   [Contributing](#-contributing)
-   [License](#-license)

## 🎯 Project Overview

PDF Master Pro aims to bring essential document workflows into one
mobile application:

-   Scan paper documents using a phone camera.
-   Detect document boundaries, crop and straighten pages.
-   Enhance scanned images for readability.
-   Create PDFs from images and documents.
-   Recognize text in multiple languages using on-device OCR.
-   Create searchable PDFs from scanned pages.
-   Organize and manage documents locally.
-   Work without requiring users to upload private documents to a cloud
    service.

The application will use a modular architecture so scanning, OCR and PDF
processing can evolve independently.

## ✨ Core Features

### 1. Smart Document Scanner --- planned

-   Camera-based document capture.
-   Automatic document edge detection.
-   Manual corner adjustment and cropping.
-   Perspective correction.
-   Image rotation and enhancement.
-   Color, grayscale and black-and-white filters.
-   Multi-page scanning.
-   ID card and certificate scanning.
-   Retake, reorder and delete scanned pages.

### 2. PDF Maker --- partially implemented

-   Create PDF documents.
-   Convert images into PDF pages.
-   Combine multiple images into one PDF.
-   Select page size and orientation.
-   Save generated PDFs in the app's local document library.

### 3. Multilingual OCR --- planned

-   Extract text from scanned images.
-   Process scanned documents page by page.
-   Search and select recognized text.
-   Generate searchable PDFs while preserving the page image.
-   Select OCR language packs.
-   Support offline recognition using installed language data.

### 4. PDF Management --- planned

-   Merge PDF files.
-   Split PDFs.
-   Rotate and reorder pages.
-   Delete and extract pages.
-   Compress PDF files.
-   View and search documents.

### 5. PDF Conversion --- planned

-   Images to PDF.
-   PDF pages to images.
-   PDF to editable document formats, subject to conversion quality and
    platform support.
-   Export and share documents.

### 6. Document Security --- planned

-   Local app-private document storage.
-   Password-protected PDF creation where supported.
-   Document permissions and signing workflows.
-   Safe deletion and clear error handling.

## 📱 Low-End Device Compatibility

Low-end device support is a core design requirement, not an
afterthought. The application will be optimized for budget smartphones
and older supported devices.

### Device profiles

  -----------------------------------------------------------------------
  Profile                 Target device           Intended behavior
  ----------------------- ----------------------- -----------------------
  Lite                    2 GB RAM class          Lower capture
                                                  resolution,
                                                  one-page-at-a-time
                                                  processing, limited
                                                  background work

  Standard                3--4 GB RAM class       Balanced scan quality
                                                  and processing

  High performance        6 GB RAM or more        Higher-resolution
                                                  capture and larger
                                                  workloads where
                                                  supported
  -----------------------------------------------------------------------

These are **design targets, not guaranteed minimum requirements**.
Actual compatibility depends on the device, operating-system version,
available memory, camera hardware and OCR language model. We will
establish supported minimum specifications through real-device testing.

### Optimization strategy

1.  Offer low, balanced and high scan-quality settings.
2.  Resize images before OCR when appropriate.
3.  Process one page at a time on low-memory devices.
4.  Avoid loading every page of a large PDF into memory.
5.  Compress images with a user-selectable quality setting.
6.  Keep OCR language packs optional and downloadable on demand.
7.  Allow users to cancel long-running processing safely.
8.  Preserve original captures until the user confirms the processed
    result.
9.  Show clear progress and recoverable error messages.
10. Test performance on physical low-end phones, not only emulators.

### Lite Mode

Lite Mode will prioritize reliability and low memory usage:

-   Lower-resolution capture option.
-   Single-page OCR processing.
-   Smaller image previews.
-   No unnecessary background processing.
-   Optional language packs rather than bundling every model.
-   Explicit controls for image quality and PDF size.

## 🧰 Technology Stack

  -----------------------------------------------------------------------
  Layer                   Technology              Purpose
  ----------------------- ----------------------- -----------------------
  Mobile framework        Flutter                 Shared Android and iOS
                                                  application

  Language                Dart                    Mobile application
                                                  logic

  UI                      Material 3              Responsive mobile
                                                  interface

  Camera and gallery      Flutter plugins /       Image capture and
                          platform APIs           import

  Image processing        OpenCV (planned         Detection, perspective
                          integration)            correction and
                                                  enhancement

  OCR                     Tesseract or another    Offline text
                          compatible on-device    recognition
                          OCR runtime             

  PDF generation          Dart `pdf` package      Create PDF files

  PDF preview/printing    `printing` package      Preview and printing
                                                  workflows

  Local files             `path_provider` and     Document storage
                          app-private storage     

  Local preferences       `shared_preferences`    Lightweight settings

  Database                SQLite (planned)        Document metadata and
                                                  indexing
  -----------------------------------------------------------------------

Package and plugin choices will be validated for current Flutter,
Android and iOS compatibility before each integration. Native platform
support and licensing must be checked before release.

## 🏗️ Architecture

``` text
                    PDF Master Pro
                           |
                 Flutter Mobile UI
                    /          \
             Android            iOS
                    \          /
                 Application Services
                           |
       +-------------------+-------------------+
       |                   |                   |
  Scanner Service      OCR Service         PDF Service
       |                   |                   |
 Camera / Gallery     Local OCR models     Create / Manage
       |                   |                   |
 Image Processing     Language Packs       PDF Documents
       +-------------------+-------------------+
                           |
                    Local Storage
                           |
              App-private files + metadata
```

The initial release is designed to work without a backend server. A
backend may be considered later as an optional service, but it must not
be required for basic scanning, OCR or PDF creation.

## 📂 Project Structure

The project will grow toward the following structure:

``` text
pdf_master_pro/
│
├── android/
├── ios/
├── assets/
│   ├── images/
│   ├── icons/
│   └── ocr/
│       └── language_packs/
│
├── lib/
│   ├── main.dart
│   │
│   ├── models/
│   │   └── document_item.dart
│   │
│   ├── screens/
│   │   ├── home_screen.dart
│   │   ├── scanner_screen.dart
│   │   ├── library_screen.dart
│   │   └── settings_screen.dart
│   │
│   ├── services/
│   │   ├── document_service.dart
│   │   ├── scanner_service.dart
│   │   ├── image_processing_service.dart
│   │   ├── ocr_service.dart
│   │   └── pdf_service.dart
│   │
│   ├── widgets/
│   └── utils/
│
├── test/
├── pubspec.yaml
├── analysis_options.yaml
└── README.md
```

The folders for future modules are architectural targets; they may not
all exist in the current Phase 1 starter.

## 🚀 Getting Started

### Prerequisites

-   Flutter stable SDK.
-   Dart SDK compatible with the selected Flutter release.
-   Android Studio and Android SDK for Android development.
-   Visual Studio Code or Android Studio.
-   A physical Android device or Android emulator.
-   macOS and Xcode for building and signing iOS applications.

**iOS build note:** You can write shared Flutter code on Windows, but
compiling, signing and distributing an iOS application requires macOS
and Xcode.

### 1. Clone the repository

Replace the URL with the actual repository URL:

``` bash
git clone https://github.com/YOUR_USERNAME/pdf-master-pro.git
cd pdf-master-pro
```

### 2. Generate platform folders if they are missing

``` bash
flutter create --platforms=android,ios .
```

### 3. Install dependencies

``` bash
flutter pub get
```

### 4. Check the development environment

``` bash
flutter doctor -v
```

Resolve the reported Android toolchain issues before running on an
Android device.

### 5. List available devices

``` bash
flutter devices
```

### 6. Run the application

``` bash
flutter run
```

## 🔤 OCR and Language Support

The project intends to support a broad range of Indian and international
languages. Language availability will depend on the OCR engine and the
trained-data files available for that engine.

Initial language priorities:

-   English
-   Hindi
-   Sanskrit
-   Marathi
-   Gujarati
-   Bengali
-   Tamil
-   Telugu
-   Punjabi
-   Urdu
-   Arabic
-   French
-   German
-   Spanish
-   Chinese
-   Japanese
-   Korean
-   Russian

### Language-pack strategy

-   Do not bundle every language model in the initial application
    download.
-   Let users install only the languages they need.
-   Store downloaded models locally.
-   Show language-pack size before download.
-   Allow users to remove unused packs.
-   Keep OCR functional offline after the required model is installed.

Recognition quality varies with print quality, font, page condition,
language model and device performance. Handwriting recognition is a
separate, more difficult capability and is not guaranteed by standard
OCR.

## 🔒 Privacy and Offline Processing

PDF Master Pro follows an offline-first approach:

-   Documents are stored in app-private local storage by default.
-   Basic scanning and PDF creation should not require an account.
-   On-device OCR is the target for text recognition.
-   No mandatory cloud upload is planned.
-   Optional online features, if introduced, must be clearly identified
    and require user consent.

Users should export or back up important documents because uninstalling
an application or clearing its data may remove locally stored files.

## 🗺️ Development Roadmap

  -----------------------------------------------------------------------
  Phase                   Deliverable             Status
  ----------------------- ----------------------- -----------------------
  1                       Flutter foundation,     Initial implementation
                          dashboard, local        
                          library and sample PDF  
                          creation                

  2                       Camera scanner, edge    Planned
                          detection, cropping and 
                          enhancement             

  3                       Offline multilingual    Planned
                          OCR and searchable PDFs 

  4                       PDF merge, split,       Planned
                          rotate and compression  

  5                       PDF viewer, annotations Planned
                          and editing             

  6                       Document conversion     Planned

  7                       Lite Mode, memory       Planned
                          optimization and device 
                          compatibility testing   

  8                       Security, accessibility Planned
                          and release testing     

  9                       Android and iOS release Planned
  -----------------------------------------------------------------------

## 🧪 Testing

Testing will cover:

-   Android and iOS device compatibility.
-   Low-memory and older supported phones.
-   Camera permission and capture behavior.
-   Gallery import and file handling.
-   Multi-page document processing.
-   OCR accuracy across supported languages.
-   PDF rendering and export.
-   Large documents and low-storage conditions.
-   App interruption, cancellation and recovery.
-   Offline operation and privacy behavior.

Example Flutter checks:

``` bash
flutter analyze
flutter test
flutter run
```

## 🤝 Contributing

Contributions, bug reports and feature suggestions are welcome.

When submitting a bug report, include:

-   Device model.
-   Android or iOS version.
-   Available RAM, if known.
-   Steps to reproduce the issue.
-   Expected and actual behavior.
-   Error logs or screenshots, after removing private document
    information.

## 📄 License

A project license has not yet been selected. Choose and add a license
before publishing or accepting external contributions. Review the
licenses and redistribution terms of all third-party packages, OCR
engines and language data before distributing the application.

------------------------------------------------------------------------

## PDF Master Pro

**Scan. Create. Recognize. Manage.**

One lightweight, privacy-focused document workspace for Android and iOS.
