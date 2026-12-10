import 'dart:convert';
import 'dart:io';
import 'dart:ui';
import 'package:flutter_test/flutter_test.dart';
import 'package:pdf_master_pro/services/ocr_service.dart';
import 'package:pdf_master_pro/services/pdf_service.dart';

void main() {
  test('OCR text layer is added as invisible text', () async {
    final png = base64Decode(
        'iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8BQDwAEhQGAhKmMIQAAAABJRU5ErkJggg==');
    final f = File('${Directory.systemTemp.path}/t.png')..writeAsBytesSync(png);
    final doc = await PdfService().buildDocument([f.path], compress: false, ocr: [
      const OcrPage([OcrLine('Hello', Rect.fromLTWH(0, 0, 1, 1))], Size(1, 1)),
    ]);
    final text = latin1.decode(await doc.save());
    expect(text, startsWith('%PDF'));
    expect(text, contains('3 Tr')); // render mode 3 = invisible
  });
}
