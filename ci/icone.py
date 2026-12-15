"""
Génère l'icône « Ombre longue » de KeePlus, dans le style de l'icône de ChessPlus : bouclier
géométrique crème à tête pointue, « + » et ligne de structure en creux, ombre plate à 45° gris
sombre, sur un fond gris.

Produit :
- l'image de référence doc/design/icones/icone-ombre-longue.png (1024 px), son SVG et sa version
  monochrome (silhouette blanche évidée, fond transparent, sans ombre) ;
- l'icône adaptative Android : calques de fond et de premier plan par densité
  (app/src/main/res/mipmap-*/ic_launcher_*.png), version monochrome vectorielle
  (app/src/main/res/drawable/ic_launcher_monochrome.xml) ;
- l'icône Windows, en carré arrondi : desktop/icons/keeplus.ico (exécutable) et
  desktop/src/main/resources/icone.png (fenêtre, zone de notification) ; le même carré
  arrondi sert de logo au README (doc/images/logo.png) ;
- les tracés du logo pour l'appli (ui/.../theme/LogoShape.kt), dessinés par Logo.kt : logo
  des écrans, des cartes de saisie et de la fenêtre de mise à jour, bouclier flou du décor.

Le rendu passe par Edge sans fenêtre (headless), sous Windows, puis Pillow réduit les images ;
à relancer à la main seulement : python ci/icone.py
"""
import io
import math
import os
import struct
import subprocess
import tempfile

from PIL import Image

kRoot = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
kEdge = r'C:\Program Files (x86)\Microsoft\Edge\Application\msedge.exe'
kDocs = os.path.join(kRoot, 'doc', 'design', 'icones')
kRes  = os.path.join(kRoot, 'app', 'src', 'main', 'res')
kKt   = os.path.join(kRoot, 'ui', 'src', 'commonMain', 'kotlin', 'fr', 'maubin', 'keeplus', 'ui', 'theme', 'LogoShape.kt')

# Couleurs : gris à peine bleuté (HSL 240°, 4 %, 28 %), ombre 6 points plus sombre, crème.
kGray   = '#45454A'
kShadow = '#36363A'
kCream  = '#F4F2EE'

# Bouclier dans le repère 0..100 de l'icône : 45 % × 52 %, un peu à gauche pour laisser la
# place à l'ombre, entièrement dans le cercle central de 66 %.
kLeft   = 25.5
kTop    = 24.0
kWidth  = 45.0
kHeight = 52.0

# Contour du bouclier en coordonnées réduites (0..1), repris du logo : tête pointue, épaules
# vives, flancs droits, pointe en bas.
kTopRight = ((0.5, 0.0), (0.643, 0.071), (0.810, 0.104), (1.0, 0.115))	# tête, de la pointe à l'épaule droite
kSideEnd  = 0.459															# bas du flanc droit
kBottom   = ((1.0, kSideEnd), (1.0, 0.732), (0.786, 0.902), (0.5, 1.0))	# du flanc droit à la pointe

# Creux : ligne de structure parallèle au contour droit, et « + » au centre.
kStroke     = 1.7		# épaisseur du trait en creux (1,7 % de l'icône)
kInset      = 4.6		# distance entre le contour et l'axe du trait
kStrokeFrom = 3.2		# début du trait : distance à l'axe du bouclier, en haut
kStrokeTo   = 7.0		# fin du trait : distance à l'axe du bouclier, en bas
kSamples    = 160		# points par courbe du trait
kPlusY      = 0.45		# centre du « + » (hauteur réduite)
kPlusArm    = 6.6		# demi-longueur des branches
kPlusHalf   = 1.6		# demi-épaisseur des branches

# Ombre : bande à 45° entre l'épaule droite et le point du bas gauche où le contour est
# parallèle à la diagonale, prolongée jusqu'au-delà du bord du calque Android.
kShadowReach = 200.0

# Icône adaptative Android : calque de 108 dp autour de la zone visible de 72 dp, soit de -25 à
# 125 dans le repère 0..100 ; taille du calque en pixels par densité.
kLayerBox  = '-25 -25 150 150'
kLayerHigh = 864
kDensities = {'mdpi': 108, 'hdpi': 162, 'xhdpi': 216, 'xxhdpi': 324, 'xxxhdpi': 432}

# Icône Windows : carré arrondi ; en dessous de kIcoBare pixels, les creux disparaissent et sont
# omis plutôt qu'épaissis.
kRound    = 20
kIcoSizes = (16, 24, 32, 48, 64, 128, 256)
kIcoBare  = 24
kWindow   = 256
kReadme   = 512		# côté du logo du README


def n(inValue):
	"""Nombre au format des tracés SVG."""
	return f'{inValue:.2f}'.rstrip('0').rstrip('.')


def at(inU, inV):
	"""Point de l'icône pour des coordonnées réduites du bouclier."""
	return (kLeft + inU * kWidth, kTop + inV * kHeight)


def mirror(inPoint):
	"""Symétrique d'un point réduit par rapport à l'axe du bouclier."""
	return (1.0 - inPoint[0], inPoint[1])


def pt(inPoint):
	"""Point réduit au format SVG."""
	vX, vY = at(*inPoint)
	return f'{n(vX)} {n(vY)}'


def polygon(inPoints):
	"""Tracé SVG fermé d'une suite de points de l'icône."""
	return 'M' + ' L'.join(f'{n(vX)} {n(vY)}' for vX, vY in inPoints) + ' Z'


def shield():
	"""Tracé SVG du bouclier."""
	vLeftTop    = [mirror(vP) for vP in reversed(kTopRight)]
	vLeftBottom = [mirror(vP) for vP in reversed(kBottom)]
	return (
		f'M{pt(kTopRight[0])} C{pt(kTopRight[1])} {pt(kTopRight[2])} {pt(kTopRight[3])} '
		f'L{pt(kBottom[0])} C{pt(kBottom[1])} {pt(kBottom[2])} {pt(kBottom[3])} '
		f'C{pt(vLeftBottom[1])} {pt(vLeftBottom[2])} {pt(vLeftBottom[3])} '
		f'L{pt(vLeftTop[0])} C{pt(vLeftTop[1])} {pt(vLeftTop[2])} {pt(vLeftTop[3])} Z'
	)


def bezier(inCurve, inT):
	"""Point et tangente (repère de l'icône) d'une courbe de Bézier cubique réduite."""
	vP = [at(*vC) for vC in inCurve]
	vS = 1.0 - inT
	vPoint = tuple(
		vS ** 3 * vP[0][i] + 3 * vS ** 2 * inT * vP[1][i] + 3 * vS * inT ** 2 * vP[2][i] + inT ** 3 * vP[3][i] for i in range(2)
	)
	vTangent = tuple(
		3 * vS ** 2 * (vP[1][i] - vP[0][i]) + 6 * vS * inT * (vP[2][i] - vP[1][i]) + 3 * inT ** 2 * (vP[3][i] - vP[2][i]) for i in range(2)
	)
	return vPoint, vTangent


def parallel(inCurve, inDistance):
	"""Points de la courbe parallèle à [inDistance] vers l'intérieur (parcours dans le sens horaire)."""
	vPoints = []
	for i in range(kSamples + 1):
		(vX, vY), (vDx, vDy) = bezier(inCurve, i / kSamples)
		vLength = math.hypot(vDx, vDy)
		vPoints.append((vX - vDy / vLength * inDistance, vY + vDx / vLength * inDistance))
	return vPoints


def edge(inDistance):
	"""Bord du trait de structure à [inDistance] du contour : tête droite, angle vif, flanc, bas droit."""
	vAxis   = kLeft + kWidth / 2
	vInnerX = kLeft + kWidth - inDistance
	vCenter = parallel(kTopRight, kInset)
	vHead   = [vP for vC, vP in zip(vCenter, parallel(kTopRight, inDistance)) if vC[0] >= vAxis + kStrokeFrom and vP[0] < vInnerX]
	vSlope  = (vHead[-1][1] - vHead[-2][1]) / (vHead[-1][0] - vHead[-2][0])
	vCorner = (vInnerX, vHead[-1][1] + (vInnerX - vHead[-1][0]) * vSlope)
	vFoot   = [vP for vC, vP in zip(parallel(kBottom, kInset), parallel(kBottom, inDistance)) if vC[0] >= vAxis + kStrokeTo]
	return vHead + [vCorner] + vFoot


def structure():
	"""Tracé SVG de la ligne de structure, en surface : extrémités coupées droit, angle vif."""
	return polygon(edge(kInset - kStroke / 2) + list(reversed(edge(kInset + kStroke / 2))))


def plus():
	"""Tracé SVG du « + »."""
	vCx, vCy = at(0.5, kPlusY)
	vA, vL = kPlusHalf, kPlusArm
	vCorners = [(-vA, -vL), (vA, -vL), (vA, -vA), (vL, -vA), (vL, vA), (vA, vA), (vA, vL), (-vA, vL), (-vA, vA), (-vL, vA), (-vL, -vA), (-vA, -vA)]
	return polygon([(vCx + vDx, vCy + vDy) for vDx, vDy in vCorners])


def shadowPath():
	"""Tracé SVG de l'ombre longue. La bande à 45° est bornée par les deux points extrêmes du
	bouclier dans la direction perpendiculaire (épaule droite ; point du bas gauche où le contour
	est parallèle à la diagonale) ; elle passe sous le bouclier, qui en cache le reste."""
	vShoulder = at(*kTopRight[3])
	vCurve    = [mirror(vP) for vP in reversed(kBottom)]
	vTangent  = min((bezier(vCurve, i / 4000)[0] for i in range(4001)), key=lambda vP: vP[0] - vP[1])
	vFar      = kShadowReach
	return polygon([vShoulder, (vShoulder[0] + vFar, vShoulder[1] + vFar), (vTangent[0] + vFar, vTangent[1] + vFar), vTangent])


def shadow():
	"""Ombre longue, plate, couleur du fond assombrie."""
	return f'<path d="{shadowPath()}" fill="{kShadow}"/>'


def subject(inCuts=True):
	"""Bouclier crème, avec ses creux couleur du fond si [inCuts]."""
	vCuts = f'<path d="{plus()}" fill="{kGray}"/><path d="{structure()}" fill="{kGray}"/>' if inCuts else ''
	return f'<path d="{shield()}" fill="{kCream}"/>' + vCuts


def background(inBox):
	"""Fond gris sur la zone [inBox] (x, y, côté)."""
	vX, vY, vSide = inBox
	return f'<rect x="{vX}" y="{vY}" width="{vSide}" height="{vSide}" fill="{kGray}"/>'


def icon(inCuts=True):
	"""Icône complète : fond, ombre, bouclier et creux."""
	return background((0, 0, 100)) + shadow() + subject(inCuts)


def rounded(inCuts=True):
	"""Icône en carré arrondi (Windows) : tout est découpé par l'arrondi."""
	return (
		f'<defs><clipPath id="carre"><rect width="100" height="100" rx="{kRound}"/></clipPath></defs>'
		f'<g clip-path="url(#carre)">{icon(inCuts)}</g>'
	)


def monochrome():
	"""Silhouette blanche, creux évidés, fond transparent (icônes à thème)."""
	return f'<path d="{shield()} {plus()} {structure()}" fill="white" fill-rule="evenodd"/>'


def svg(inBody, inSize, inBox='0 0 100 100'):
	"""Document SVG carré de [inSize] pixels."""
	return f'<svg xmlns="http://www.w3.org/2000/svg" width="{inSize}" height="{inSize}" viewBox="{inBox}">{inBody}</svg>'


def render(inSvg, inSize, inPath):
	"""Rend un SVG en PNG transparent avec Edge sans fenêtre."""
	with tempfile.TemporaryDirectory() as vDir:
		vHtml = os.path.join(vDir, 'icone.html')
		with open(vHtml, 'w', encoding='utf-8') as vFile:
			vFile.write(f'<html><body style="margin:0;background:transparent">{inSvg}</body></html>')
		subprocess.run(
			[
				kEdge, '--headless=new', '--disable-gpu', '--hide-scrollbars', '--default-background-color=00000000',
				f'--screenshot={inPath}', f'--window-size={inSize},{inSize}', 'file:///' + vHtml.replace(os.sep, '/'),
			],
			check=True,
			capture_output=True,
		)


def image(inSvg, inSize):
	"""Image Pillow d'un SVG rendu à [inSize] pixels."""
	with tempfile.TemporaryDirectory() as vDir:
		vPath = os.path.join(vDir, 'rendu.png')
		render(inSvg, inSize, vPath)
		with Image.open(vPath) as vImage:
			return vImage.convert('RGBA')


def png(inImage):
	"""Image encodée en PNG."""
	vOut = io.BytesIO()
	inImage.save(vOut, 'PNG', optimize=True)
	return vOut.getvalue()


def ico(inImages):
	"""Fichier .ico (Windows) : une image PNG par taille, en petit-boutiste."""
	vData   = {vSize: png(vImage) for vSize, vImage in inImages.items()}
	vOffset = 6 + 16 * len(vData)
	vHead   = struct.pack('<HHH', 0, 1, len(vData))
	for vSize, vBytes in vData.items():
		vSide  = 0 if vSize >= 256 else vSize
		vHead += struct.pack('<BBBBHHII', vSide, vSide, 0, 0, 1, 32, len(vBytes), vOffset)
		vOffset += len(vBytes)
	return vHead + b''.join(vData.values())


def vector():
	"""Drawable vectoriel monochrome d'Android : zone visible de 72 dp centrée dans 108 dp."""
	return (
		'<?xml version="1.0" encoding="utf-8"?>\n'
		'<!-- Généré par ci/icone.py : bouclier évidé du « + » et de la ligne de structure, pour les icônes thématiques. -->\n'
		'<vector xmlns:android="http://schemas.android.com/apk/res/android"\n'
		'\tandroid:width="108dp"\n'
		'\tandroid:height="108dp"\n'
		'\tandroid:viewportWidth="108"\n'
		'\tandroid:viewportHeight="108">\n'
		'\t<group\n'
		'\t\tandroid:scaleX="0.72"\n'
		'\t\tandroid:scaleY="0.72"\n'
		'\t\tandroid:translateX="18"\n'
		'\t\tandroid:translateY="18">\n'
		'\t\t<path\n'
		'\t\t\tandroid:fillColor="#FF000000"\n'
		'\t\t\tandroid:fillType="evenOdd"\n'
		f'\t\t\tandroid:pathData="{shield()} {plus()} {structure()}" />\n'
		'\t</group>\n'
		'</vector>\n'
	)


def kotlin():
	"""Fichier Kotlin des tracés du logo (repère 0..100 de l'icône), lu par Logo.kt."""
	vLines = [
		'package fr.maubin.keeplus.ui.theme',
		'',
		'/*',
		"\tTracés du logo « Ombre longue », dans le repère 0..100 de l'icône.",
		'\tGénéré par ci/icone.py : ne pas modifier à la main.',
		'*/',
		'',
		f'internal const val kLogoShield    = "{shield()}"\t// bouclier',
		f'internal const val kLogoPlus      = "{plus()}"\t// « + » en creux',
		f'internal const val kLogoStructure = "{structure()}"\t// ligne de structure en creux',
		f'internal const val kLogoShadow    = "{shadowPath()}"\t// ombre longue',
		f'internal const val kLogoRound     = {kRound}f\t\t// arrondi du carré (logo hors icône adaptative)',
		f'internal const val kLogoLeft      = {kLeft}f\t\t// rectangle du bouclier : gauche, haut, largeur, hauteur',
		f'internal const val kLogoTop       = {kTop}f',
		f'internal const val kLogoWidth     = {kWidth}f',
		f'internal const val kLogoHeight    = {kHeight}f',
		f'internal const val kLogoGray      = 0xFF{kGray[1:]}\t// fond',
		f'internal const val kLogoDark      = 0xFF{kShadow[1:]}\t// ombre',
		f'internal const val kLogoCream     = 0xFF{kCream[1:]}\t// bouclier',
	]
	return '\n'.join(vLines) + '\n'


def write(inPath, inBytes):
	"""Écrit un fichier généré et l'annonce."""
	os.makedirs(os.path.dirname(inPath), exist_ok=True)
	with open(inPath, 'wb') as vFile:
		vFile.write(inBytes)
	print(os.path.relpath(inPath, kRoot))


def main():
	"""Référence, icône adaptative Android, icône Windows, tracés du logo pour l'appli."""
	# Référence : zone visible seule, 1024 px.
	vIcon = svg(icon(), 1024)
	write(os.path.join(kDocs, 'icone-ombre-longue.svg'), vIcon.encode('utf-8'))
	write(os.path.join(kDocs, 'icone-ombre-longue.png'), png(image(vIcon, 1024)))
	write(os.path.join(kDocs, 'icone-ombre-longue-monochrome.png'), png(image(svg(monochrome(), 1024), 1024)))

	# Android : calques de 108 dp rendus en grand, puis réduits pour chaque densité.
	vLayers = {
		'background': image(svg(background((-25, -25, 150)), kLayerHigh, kLayerBox), kLayerHigh),
		'foreground': image(svg(shadow() + subject(), kLayerHigh, kLayerBox), kLayerHigh),
	}
	for vDensity, vSize in kDensities.items():
		for vName, vLayer in vLayers.items():
			write(os.path.join(kRes, f'mipmap-{vDensity}', f'ic_launcher_{vName}.png'), png(vLayer.resize((vSize, vSize), Image.LANCZOS)))
	write(os.path.join(kRes, 'drawable', 'ic_launcher_monochrome.xml'), vector().encode('utf-8'))

	# Windows : carré arrondi, sans creux dans les plus petites tailles.
	vFull = image(svg(rounded(), 1024), 1024)
	vBare = image(svg(rounded(False), 1024), 1024)
	vIco  = {vSize: (vFull if vSize > kIcoBare else vBare).resize((vSize, vSize), Image.LANCZOS) for vSize in kIcoSizes}
	write(os.path.join(kRoot, 'desktop', 'icons', 'keeplus.ico'), ico(vIco))
	write(os.path.join(kRoot, 'desktop', 'src', 'main', 'resources', 'icone.png'), png(vFull.resize((kWindow, kWindow), Image.LANCZOS)))
	write(os.path.join(kRoot, 'doc', 'images', 'logo.png'), png(vFull.resize((kReadme, kReadme), Image.LANCZOS)))

	# Appli : tracés du logo pour Logo.kt.
	write(kKt, kotlin().encode('utf-8'))


if __name__ == '__main__':
	main()
