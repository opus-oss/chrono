import 'package:clock_app/theme/types/color_scheme.dart';
import 'package:clock_app/theme/types/style_theme.dart';
import 'package:flutter/material.dart';

/// Palettes from the Opus theme for Obsidian (github.com/opus-oss/obsidian-opus).
List<ColorSchemeData> opusColorSchemes = [
  ColorSchemeData(
    name: 'Opus Dark',
    background: const Color(0xFF1B1E1F),
    onBackground: const Color(0xFFE7E4D9),
    card: const Color(0xFF222627),
    onCard: const Color(0xFFE7E4D9),
    accent: const Color(0xFFD98A3D),
    onAccent: const Color(0xFF1B1E1F),
    shadow: const Color(0xFF000000),
    outline: const Color(0xFF353B3C),
    error: const Color(0xFFD0655C),
    onError: const Color(0xFF1B1E1F),
    isDefault: true,
  ),
  ColorSchemeData(
    name: 'Opus Parchment',
    background: const Color(0xFFE0CFB0),
    onBackground: const Color(0xFF2B2114),
    card: const Color(0xFFE8D9BF),
    onCard: const Color(0xFF2B2114),
    accent: const Color(0xFFB0631F),
    onAccent: const Color(0xFFFFF7E8),
    shadow: const Color(0xFF000000),
    outline: const Color(0xFFC9B792),
    error: const Color(0xFFB23E37),
    onError: const Color(0xFFFFF7E8),
    isDefault: true,
  ),
  ColorSchemeData(
    name: 'Citrinitas Dark',
    background: const Color(0xFF21201C),
    onBackground: const Color(0xFFE6DCC9),
    card: const Color(0xFF292824),
    onCard: const Color(0xFFE6DCC9),
    accent: const Color(0xFFD79921),
    onAccent: const Color(0xFF21201C),
    shadow: const Color(0xFF000000),
    outline: const Color(0xFF37342E),
    error: const Color(0xFFD65D4E),
    onError: const Color(0xFF21201C),
    isDefault: true,
  ),
  ColorSchemeData(
    name: 'Citrinitas Light',
    background: const Color(0xFFF2EDDC),
    onBackground: const Color(0xFF3A332A),
    card: const Color(0xFFF6F3E5),
    onCard: const Color(0xFF3A332A),
    accent: const Color(0xFFB5741A),
    onAccent: const Color(0xFFFDFCF3),
    shadow: const Color(0xFF000000),
    outline: const Color(0xFFE3DCC9),
    error: const Color(0xFFAF3A2B),
    onError: const Color(0xFFFDFCF3),
    isDefault: true,
  ),
];

/// Flat panels with a hairline border and Opus's medium radius.
List<StyleTheme> opusStyleThemes = [
  StyleTheme(
    name: 'Opus',
    shadowElevation: 0,
    shadowOpacity: 0,
    shadowBlurRadius: 0,
    shadowSpreadRadius: 0,
    borderRadius: 9,
    borderWidth: 1,
    isDefault: true,
  ),
];
