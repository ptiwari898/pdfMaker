import 'dart:io';
import 'dart:ui';
import 'package:google_mlkit_text_recognition/google_mlkit_text_recognition.dart';
import 'package:flutter/services.dart';
import 'package:path_provider/path_provider.dart';
import 'package:printing/printing.dart';

/// Quick, on-device OCR of page images (ML Kit). One page at a time for low RAM.
Future<String> mlKitText(List<String> imagePaths, TextRecognitionScript script) async {
  final r = TextRecognizer(script: script);
  try {
    final out = StringBuffer();
    for (final p in imagePaths) {
      out.writeln((await r.processImage(InputImage.fromFilePath(p))).text);
    }
    return out.toString().trim();
  } finally {
    r.close();
  }
}

const _indra = MethodChannel('com.pdfmasterpro/indra_ocr');
Future<void>? _indraInit;

/// Copies the bundled INT8 models out of assets (the native engine needs file paths) and starts it once.
Future<void> _initIndra() => _indraInit ??= () async {
      final dir = Directory('${(await getApplicationSupportDirectory()).path}/ocr_models')..createSync(recursive: true);
      final paths = <String, String>{};
      for (final n in ['det_int8.onnx', 'rec_world_int8.onnx', 'meta.json']) {
        final f = File('${dir.path}/$n');
        if (!f.existsSync() || f.lengthSync() == 0) {
          final d = await rootBundle.load('assets/models/$n');
          await f.writeAsBytes(d.buffer.asUint8List(d.offsetInBytes, d.lengthInBytes), flush: true);
        }
        paths[n] = f.path;
      }
      await _indra.invokeMethod('initialize',
          {'detPath': paths['det_int8.onnx'], 'recPath': paths['rec_world_int8.onnx'], 'metaPath': paths['meta.json']});
    }()
      ..ignore();

/// On-device Indra OCR of a saved PDF (Android). Pages are rasterized and read one at a time.
Future<String> indraText(File pdf) async {
  await _initIndra().onError((e, _) {
    _indraInit = null; // allow a retry after a failed start
    throw e!;
  });
  final tmp = await getTemporaryDirectory();
  final out = <String>[];
  var i = 0;
  await for (final page in Printing.raster(await pdf.readAsBytes(), dpi: 200)) {
    final img = File('${tmp.path}/ocr_page.png')..writeAsBytesSync(await page.toPng());
    try {
      final t = await _indra.invokeMethod<String>('extractText', {'imagePath': img.path});
      out.add('--- Page ${++i} ---\n${t?.trim() ?? ''}');
    } finally {
      img.deleteSync();
    }
  }
  return out.join('\n\n');
}

class OcrLine {
  const OcrLine(this.text, this.box);
  final String text;
  final Rect box; // image pixels
}

class OcrPage {
  const OcrPage(this.lines, this.size);
  final List<OcrLine> lines;
  final Size size;
}

/// Latin lines with boxes for a searchable-PDF text layer.
/// shortcut: Latin only (the PDF's built-in font has no Indic glyphs), EXIF rotation ignored; upgrade by bundling a Noto font.
Future<OcrPage> mlKitPage(String path) async {
  final r = TextRecognizer();
  try {
    final text = await r.processImage(InputImage.fromFilePath(path));
    final d = await ImageDescriptor.encoded(await ImmutableBuffer.fromUint8List(await File(path).readAsBytes()));
    return OcrPage(
      [for (final b in text.blocks) for (final l in b.lines) OcrLine(l.text, l.boundingBox)],
      Size(d.width.toDouble(), d.height.toDouble()),
    );
  } finally {
    r.close();
  }
}
