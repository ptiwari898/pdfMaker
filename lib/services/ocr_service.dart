import 'dart:io';
import 'dart:ui';
import 'package:google_mlkit_text_recognition/google_mlkit_text_recognition.dart';
import 'package:http/http.dart' as http;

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

/// Accurate OCR of a saved PDF by an Indra OCR server (see server/indra_server.py).
Future<String> indraText(File pdf, String serverUrl) async {
  final res = await http
      .post(Uri.parse('${serverUrl.replaceAll(RegExp(r'/+$'), '')}/ocr'),
          headers: {'Content-Type': 'application/pdf'}, body: await pdf.readAsBytes())
      .timeout(const Duration(minutes: 10));
  if (res.statusCode != 200) throw 'Indra server: ${res.statusCode} ${res.body}';
  return res.body;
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
