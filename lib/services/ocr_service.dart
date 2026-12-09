import 'dart:io';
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
