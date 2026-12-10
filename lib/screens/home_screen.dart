import 'dart:io';
import 'package:flutter/material.dart';
import 'package:google_mlkit_document_scanner/google_mlkit_document_scanner.dart';
import 'package:image_picker/image_picker.dart';
import 'package:google_mlkit_text_recognition/google_mlkit_text_recognition.dart';
import 'package:printing/printing.dart';
import 'package:shared_preferences/shared_preferences.dart';
import '../services/ocr_service.dart';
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
  bool _searchable = false;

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
      // one page at a time keeps memory low
      final ocr = _searchable ? [for (final p in paths) await mlKitPage(p)] : null;
      await _pdf.imagesToPdf(paths, ocr: ocr);
      await _refresh();
      if (mounted) {
        ScaffoldMessenger.of(context).showSnackBar(SnackBar(
          content: const Text('PDF saved'),
          action: SnackBarAction(label: 'Quick view text', onPressed: () => _quickView(paths)),
        ));
      }
    } catch (e) {
      _error('Could not create PDF: $e');
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  void _quickView(List<String> images) => _showText(
        'Quick view (ML Kit)',
        (script) => mlKitText(images, script),
      );

  Future<void> _indra(File f) async {
    final prefs = await SharedPreferences.getInstance();
    final c = TextEditingController(text: prefs.getString('indraUrl') ?? 'http://192.168.1.10:8765');
    if (!mounted) return;
    final url = await showDialog<String>(
      context: context,
      builder: (_) => AlertDialog(
        title: const Text('Indra OCR server'),
        content: TextField(controller: c, decoration: const InputDecoration(labelText: 'Server URL')),
        actions: [
          TextButton(onPressed: () => Navigator.pop(context), child: const Text('Cancel')),
          FilledButton(onPressed: () => Navigator.pop(context, c.text.trim()), child: const Text('Run OCR')),
        ],
      ),
    );
    if (url == null || url.isEmpty) return;
    await prefs.setString('indraUrl', url);
    _showText('Indra OCR', (_) => indraText(f, url), scripts: false);
  }

  void _showText(String title, Future<String> Function(TextRecognitionScript) run, {bool scripts = true}) =>
      showModalBottomSheet(
        context: context,
        isScrollControlled: true,
        builder: (_) => _TextSheet(title: title, run: run, showScripts: scripts),
      );

  @override
  Widget build(BuildContext context) => Scaffold(
        appBar: AppBar(title: const Text('PDF Master Pro'), actions: [
          IconButton(
            tooltip: 'Searchable PDF (Latin text layer): ${_searchable ? 'on' : 'off'}',
            icon: Icon(_searchable ? Icons.manage_search : Icons.search_off),
            onPressed: () => setState(() => _searchable = !_searchable),
          ),
        ]),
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
                          trailing: PopupMenuButton<String>(
                            onSelected: (v) => v == 'indra'
                                ? _indra(f)
                                : Printing.sharePdf(bytes: f.readAsBytesSync(), filename: f.uri.pathSegments.last),
                            itemBuilder: (_) => const [
                              PopupMenuItem(value: 'share', child: Text('Share / print')),
                              PopupMenuItem(value: 'indra', child: Text('OCR with Indra')),
                            ],
                          ),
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

class _TextSheet extends StatefulWidget {
  const _TextSheet({required this.title, required this.run, required this.showScripts});
  final String title;
  final Future<String> Function(TextRecognitionScript) run;
  final bool showScripts;
  @override
  State<_TextSheet> createState() => _TextSheetState();
}

class _TextSheetState extends State<_TextSheet> {
  var _script = TextRecognitionScript.latin;
  late Future<String> _text = widget.run(_script);

  @override
  Widget build(BuildContext context) => SizedBox(
        height: MediaQuery.of(context).size.height * 0.75,
        child: Padding(
          padding: const EdgeInsets.all(16),
          child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
            Text(widget.title, style: Theme.of(context).textTheme.titleLarge),
            if (widget.showScripts)
              DropdownButton<TextRecognitionScript>(
                value: _script,
                items: const [
                  DropdownMenuItem(value: TextRecognitionScript.latin, child: Text('Latin')),
                  DropdownMenuItem(value: TextRecognitionScript.devanagiri, child: Text('Devanagari (Hindi, Marathi)')),
                  DropdownMenuItem(value: TextRecognitionScript.chinese, child: Text('Chinese')),
                  DropdownMenuItem(value: TextRecognitionScript.japanese, child: Text('Japanese')),
                  DropdownMenuItem(value: TextRecognitionScript.korean, child: Text('Korean')),
                ],
                onChanged: (v) => setState(() {
                  _script = v!;
                  _text = widget.run(_script);
                }),
              ),
            const SizedBox(height: 8),
            Expanded(
              child: FutureBuilder<String>(
                future: _text,
                builder: (_, snap) => snap.connectionState != ConnectionState.done
                    ? const Center(child: CircularProgressIndicator())
                    : SingleChildScrollView(
                        child: SelectableText(snap.hasError ? 'Error: ${snap.error}' : (snap.data!.isEmpty ? '(no text found)' : snap.data!)),
                      ),
              ),
            ),
          ]),
        ),
      );
}
