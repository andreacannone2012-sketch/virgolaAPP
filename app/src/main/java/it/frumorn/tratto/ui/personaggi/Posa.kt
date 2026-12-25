package it.frumorn.tratto.ui.personaggi

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sin

/*
 * Come sta un personaggio, in numeri. Ogni espressione è una posa e il passaggio tra due pose è
 * un'interpolazione: la bocca si piega, gli occhi si chiudono e l'orecchio si alza senza scatti.
 * Kotlin puro, senza Android né Compose, così si prova sulla JVM.
 */
enum class Espressione { RIPOSO, ASCOLTA, INDICA, PENSA, DUBBIO, FELICE, DISPIACIUTO, SBIRCIA, PARLA }

internal enum class Chi { PUNTO, ORECCHIA }

internal data class Posa(
    /** Inclinazione del corpo in gradi, positiva in senso orario. */
    val inclina: Float = 0f,
    /** Positivo si allunga, negativo si schiaccia; il volume resta circa lo stesso. */
    val allunga: Float = 0f,
    /** Altezza da terra, in frazione del lato. */
    val salto: Float = 0f,
    val sguardoX: Float = 0f,
    val sguardoY: Float = 0f,
    val occhioSx: Float = 1f,
    val occhioDx: Float = 1f,
    /** 0 = occhi aperti, 1 = occhi ad arco (contento). */
    val arco: Float = 0f,
    /** Visibilità delle sopracciglia: compaiono solo quando servono. */
    val ciglia: Float = 0f,
    /** Positivo alza l'interno delle sopracciglia (dispiaciuto). */
    val cigliaPena: Float = 0f,
    /** Alza il solo sopracciglio destro (dubbio). */
    val cigliaSu: Float = 0f,
    val boccaLarga: Float = 1f,
    /** -1 all'ingiù, +1 sorriso. */
    val curva: Float = 0.45f,
    val aperta: Float = 0f,
    val storta: Float = 0f,
    /** Punto: rotazione del ciuffo a virgola, in gradi. */
    val ciuffo: Float = 0f,
    /** Orecchia: 0 = piega adagiata sul foglio, 1 = orecchio dritto. */
    val orecchio: Float = 0f,
    /** Orecchia: grandezza della piega rispetto al foglio. */
    val piega: Float = 0.36f,
)

internal fun posaDi(chi: Chi, e: Espressione): Posa {
    val base = when (e) {
        Espressione.RIPOSO -> Posa()
        Espressione.ASCOLTA -> Posa(inclina = 5f, allunga = 0.035f, occhioSx = 1.14f, occhioDx = 1.14f,
            curva = 0.3f, boccaLarga = 0.7f, ciuffo = -14f, orecchio = 1f, piega = 0.38f)
        Espressione.INDICA -> Posa(inclina = 9f, sguardoX = 1f, sguardoY = -0.45f, curva = 0.65f,
            aperta = 0.3f, boccaLarga = 0.9f, ciuffo = 30f, orecchio = 0.85f)
        Espressione.PENSA -> Posa(inclina = -6f, sguardoX = -0.7f, sguardoY = -1f, curva = 0f,
            boccaLarga = 0.55f, storta = 0.5f, ciglia = 0.8f, cigliaSu = 0.35f, ciuffo = -28f, orecchio = 0.2f, piega = 0.33f)
        Espressione.DUBBIO -> Posa(inclina = 10f, occhioSx = 0.6f, occhioDx = 1.12f, curva = -0.12f,
            storta = 1f, boccaLarga = 0.8f, ciglia = 1f, cigliaSu = 1f, ciuffo = 42f, orecchio = 0.82f)
        Espressione.FELICE -> Posa(allunga = 0.03f, arco = 1f, curva = 1f, aperta = 0.55f,
            boccaLarga = 1.15f, ciuffo = -8f, orecchio = 0.9f)
        Espressione.DISPIACIUTO -> Posa(inclina = -4f, allunga = -0.065f, sguardoY = 0.9f, occhioSx = 0.78f,
            occhioDx = 0.78f, curva = -0.7f, boccaLarga = 0.75f, ciglia = 1f, cigliaPena = 1f, ciuffo = 68f, piega = 0.47f)
        Espressione.SBIRCIA -> Posa(inclina = -9f, sguardoX = -1f, curva = 0.5f, boccaLarga = 0.6f,
            storta = 0.35f, orecchio = 0.7f)
        Espressione.PARLA -> Posa(curva = 0.6f, aperta = 0.2f, boccaLarga = 0.85f, orecchio = 0.12f)
    }
    // Orecchia è un foglio: si inclina meno e non si schiaccia quanto una goccia.
    return if (chi == Chi.ORECCHIA) base.copy(inclina = base.inclina * 0.6f, allunga = base.allunga * 0.5f) else base
}

/** Interpolazione. [t] può superare di poco 1 (la molla rimbalza): il disegno limita ciò che serve. */
internal fun mescola(a: Posa, b: Posa, t: Float): Posa {
    fun m(x: Float, y: Float) = x + (y - x) * t
    return Posa(
        m(a.inclina, b.inclina), m(a.allunga, b.allunga), m(a.salto, b.salto),
        m(a.sguardoX, b.sguardoX), m(a.sguardoY, b.sguardoY), m(a.occhioSx, b.occhioSx),
        m(a.occhioDx, b.occhioDx), m(a.arco, b.arco), m(a.ciglia, b.ciglia), m(a.cigliaPena, b.cigliaPena),
        m(a.cigliaSu, b.cigliaSu), m(a.boccaLarga, b.boccaLarga), m(a.curva, b.curva), m(a.aperta, b.aperta),
        m(a.storta, b.storta), m(a.ciuffo, b.ciuffo), m(a.orecchio, b.orecchio), m(a.piega, b.piega),
    )
}

/** I piccoli gesti spontanei. Iniziano e finiscono sulla posa di partenza, senza salti. */
internal enum class Gesto(val durataMs: Int) {
    BATTITO(220), DOPPIO_BATTITO(460), OCCHIATA_SX(1400), OCCHIATA_DX(1400), GUIZZO(620), SALTELLO(640)
}

private fun arcoSeno(p: Float) = sin(PI.toFloat() * p.coerceIn(0f, 1f))

private fun dolce(p: Float): Float {
    val x = p.coerceIn(0f, 1f)
    return x * x * (3f - 2f * x)
}

internal fun conGesto(posa: Posa, gesto: Gesto?, p: Float): Posa {
    if (gesto == null || p <= 0f || p >= 1f) return posa
    fun chiusi(k: Float) = posa.copy(occhioSx = posa.occhioSx * (1f - k), occhioDx = posa.occhioDx * (1f - k))
    return when (gesto) {
        Gesto.BATTITO -> chiusi(arcoSeno(p))
        Gesto.DOPPIO_BATTITO -> chiusi(abs(sin(2f * PI.toFloat() * p)))
        Gesto.OCCHIATA_SX, Gesto.OCCHIATA_DX -> {
            // Va, si ferma a guardare, torna.
            val k = dolce(p / 0.18f) * dolce((1f - p) / 0.24f)
            val verso = if (gesto == Gesto.OCCHIATA_SX) -1f else 1f
            posa.copy(
                sguardoX = posa.sguardoX + (verso - posa.sguardoX) * k,
                inclina = posa.inclina + verso * 2.5f * k,
                ciuffo = posa.ciuffo - verso * 8f * k,
            )
        }
        Gesto.GUIZZO -> {
            val onda = sin(4f * PI.toFloat() * p) * (1f - p)
            posa.copy(ciuffo = posa.ciuffo + onda * 22f, orecchio = posa.orecchio + max(0f, onda) * 0.34f)
        }
        Gesto.SALTELLO -> {
            // Carica, stacca, atterra schiacciandosi. Il ciuffo e l'orecchio arrivano in ritardo.
            val carica = if (p < 0.22f) arcoSeno(p / 0.22f) else 0f
            val volo = if (p in 0.22f..0.74f) arcoSeno((p - 0.22f) / 0.52f) else 0f
            val atterra = if (p > 0.74f) arcoSeno((p - 0.74f) / 0.26f) else 0f
            val coda = if (p > 0.22f) sin(3f * PI.toFloat() * (p - 0.22f) / 0.78f) * (1f - p) else 0f
            posa.copy(
                salto = posa.salto + volo * 0.085f,
                allunga = posa.allunga - carica * 0.09f + volo * 0.055f - atterra * 0.08f,
                ciuffo = posa.ciuffo - coda * 28f,
                orecchio = posa.orecchio + max(0f, coda) * 0.5f,
            )
        }
    }
}

/**
 * Sorteggia il prossimo gesto. [caso] sta in [0, 1). Il battito è di gran lunga il più frequente;
 * gli occhi non vagano quando l'espressione sta già guardando qualcosa.
 */
internal fun prossimoGesto(e: Espressione, caso: Float): Gesto? = when {
    e == Espressione.FELICE -> if (caso < 0.3f) Gesto.GUIZZO else null
    e == Espressione.DISPIACIUTO -> if (caso < 0.8f) Gesto.BATTITO else null
    caso < 0.55f -> Gesto.BATTITO
    caso < 0.68f -> Gesto.DOPPIO_BATTITO
    e == Espressione.RIPOSO && caso < 0.78f -> Gesto.OCCHIATA_SX
    e == Espressione.RIPOSO && caso < 0.88f -> Gesto.OCCHIATA_DX
    caso < 0.97f -> Gesto.GUIZZO
    else -> Gesto.BATTITO
}

/** Apertura della bocca mentre la voce parla: sillabe irregolari, ciclo senza cuciture su [fase] 0..1. */
internal fun sillabe(fase: Float): Float {
    val a = fase * 2f * PI.toFloat()
    val v = 0.42f + 0.30f * sin(a * 7f) + 0.20f * sin(a * 11f + 1.3f) + 0.12f * sin(a * 3f + 0.4f)
    return v.coerceIn(0.04f, 0.9f)
}
