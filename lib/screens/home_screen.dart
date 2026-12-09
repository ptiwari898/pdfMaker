import 'dart:io';
import 'package:flutter/material.dart';
import 'package:google_mlkit_document_scanner/google_mlkit_document_scanner.dart';
import 'package:image_picker/image_picker.dart';
import 'package:printing/printing.dart';
import '../services/pdf_service.dart';

class HomeScreen extends StatefulWidget {
  const HomeScreen({super.key});
  @override
  State<HomeScreen> createState() => _HomeScreenState();
}

class _HomeScreenState extends State<HomeScreen> {
  final _pdf = PdfService();
  List<File> _files = [];
  bool _busy = false;

  @override
  void initState() {
    super.initState();
    _refresh();
  }

  Future<void> _refresh() async {
    final f = await _pdf.list();
    if (mounted) setState(() => _files = f);
  }

  Future<void> _scan() async {
    final scanner = DocumentScanner(
        options: DocumentScannerOptions(pageLimit: 20, isGalleryImport: true));
    try {
      final r = await scanner.scanDocument();
      await _build(r.images ?? []);
    } catch (e) {
      _error(e); // user backing out of the scanner also lands here
    } finally {
      scanner.close();
    }
  }

  Future<void> _pick() async {
    final picked = await ImagePicker().pickMultiImage(imageQuality: 80, maxWidth: 1800);
    await _build(picked.map((x) => x.path).toList());
  }

  void _error(Object e) {
    if (mounted) ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text('$e')));
  }

  Future<void> _build(List<String> paths) async {
    if (paths.isEmpty) return;
    setState(() => _busy = true);
    try {
      await _pdf.imagesToPdf(paths);
      await _refresh();
    } catch (e) {
      _error('Could not create PDF: $e');
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  @override
  Widget build(BuildContext context) => Scaffold(
        appBar: AppBar(title: const Text('PDF Master Pro')),
        body: _busy
            ? const Center(child: CircularProgressIndicator())
            : _files.isEmpty
                ? const Center(child: Text('No PDFs yet. Tap + to create one from images.'))
                : ListView(
                    children: [
                      for (final f in _files)
                        ListTile(
                          leading: const Icon(Icons.picture_as_pdf, color: Colors.red),
                          title: Text(f.uri.pathSegments.last),
                          subtitle: Text('${(f.lengthSync() / 1024).round()} KB'),
                          onTap: () => Printing.sharePdf(bytes: f.readAsBytesSync(), filename: f.uri.pathSegments.last),
                        ),
                    ],
                  ),
        floatingActionButton: Column(mainAxisSize: MainAxisSize.min, children: [
          FloatingActionButton.small(
            heroTag: 'pick',
            tooltip: 'Images to PDF',
            onPressed: _busy ? null : _pick,
            child: const Icon(Icons.add_photo_alternate),
          ),
          const SizedBox(height: 12),
          FloatingActionButton.extended(
            heroTag: 'scan',
            onPressed: _busy ? null : _scan,
            icon: const Icon(Icons.document_scanner),
            label: const Text('Scan'),
          ),
        ]),
      );
}
