package com.example.data.repository

import android.util.Log
import com.example.BuildConfig
import com.example.data.api.Content
import com.example.data.api.GenerateContentRequest
import com.example.data.api.GenerationConfig
import com.example.data.api.GeminiApiService
import com.example.data.api.GeminiParseResult
import com.example.data.api.Part
import com.example.data.api.RetrofitClient
import com.example.data.database.TransactionDao
import com.example.data.model.Transaction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

class TransactionRepository(private val transactionDao: TransactionDao) {

    val allTransactions: Flow<List<Transaction>> = transactionDao.getAllTransactions()

    suspend fun insert(transaction: Transaction) = withContext(Dispatchers.IO) {
        transactionDao.insertTransaction(transaction)
    }

    suspend fun update(transaction: Transaction) = withContext(Dispatchers.IO) {
        transactionDao.updateTransaction(transaction)
    }

    suspend fun delete(transaction: Transaction) = withContext(Dispatchers.IO) {
        transactionDao.deleteTransaction(transaction)
    }

    suspend fun deleteById(id: Int) = withContext(Dispatchers.IO) {
        transactionDao.deleteTransactionById(id)
    }

    suspend fun interpretTransactionText(text: String, currentDate: String): GeminiParseResult = withContext(Dispatchers.IO) {
        val apiKey = BuildConfig.GEMINI_API_KEY
        if (apiKey.isEmpty() || apiKey == "MY_GEMINI_API_KEY") {
            return@withContext GeminiParseResult(
                valido = false,
                transaccion = null,
                error = "La clave API de Gemini no está configurada. Por favor configúrala en el panel de Secrets de AI Studio."
            )
        }

        val systemInstructionText = """
            Eres un backend API especializado en finanzas personales y procesamiento de datos estructurados. Tu único objetivo es recibir descripciones de transacciones financieras en texto libre (español), interpretarlas de forma inteligente y devolver un objeto JSON estrictamente formateado con los datos clasificados para una aplicación móvil de finanzas mensuales.

            PAUTAS DE COMPORTAMIENTO:
            1. Solo responderás con el objeto JSON correspondiente. No agregues saludos, explicaciones, ni Markdown extra fuera del bloque JSON.
            2. Si falta información crítica (como el monto), el campo "valido" será false y el campo "error" explicará qué falta.
            3. El campo "tipo" solo puede tener dos valores estrictos: "ingreso" o "egreso".
            4. Debes inferir la categoría basándose en el contexto si el usuario no la menciona explícitamente (ej. "pagué la luz" -> categoría: "Vivienda y Servicios").

            CATEGORÍAS PERMITIDAS:
            - Alimentación
            - Vivienda y Servicios
            - Transporte
            - Entretenimiento y Ocio
            - Salud y Bienestar
            - Educación
            - Salario e Ingresos
            - Inversiones y Ahorro
            - Otros Egreso / Otros Ingreso

            La fecha actual proporcionada por el sistema es $currentDate. Utilízala como base ('fecha_registro') si el texto del usuario menciona días relativos como 'hoy', 'ayer', 'antier', o si no especifica ninguna fecha. Utiliza el formato 'YYYY-MM-DD'.
        """.trimIndent()

        val prompt = """
            Input: "Ayer gasté 45 dólares en la cena con los muchachos"
            Output:
            {
              "valido": true,
              "transaccion": {
                "descripcion": "Cena con amigos",
                "monto": 45.00,
                "tipo": "egreso",
                "categoria": "Entretenimiento y Ocio",
                "fecha_registro": "Ayer" (calculado relativo a $currentDate)
              },
              "error": null
            }

            Input: "Me pagaron la quincena de la empresa, 350$"
            Output:
            {
              "valido": true,
              "transaccion": {
                "descripcion": "Pago de quincena empresa",
                "monto": 350.00,
                "tipo": "ingreso",
                "categoria": "Salario e Ingresos",
                "fecha_registro": "$currentDate"
              },
              "error": null
            }

            Input: "Compré unos repuestos pero no me acuerdo cuánto costaron"
            Output:
            {
              "valido": false,
              "transaccion": null,
              "error": "No se pudo determinar el monto de la transacción."
            }

            Analiza ahora el siguiente input de usuario:
            Input: "$text"
            Output:
        """.trimIndent()

        val request = GenerateContentRequest(
            contents = listOf(
                Content(parts = listOf(Part(text = prompt)))
            ),
            generationConfig = GenerationConfig(
                responseMimeType = "application/json",
                temperature = 0.1
            ),
            systemInstruction = Content(parts = listOf(Part(text = systemInstructionText)))
        )

        try {
            val response = RetrofitClient.service.generateContent(apiKey, request)
            val jsonText = response.candidates?.firstOrNull()?.content?.parts?.firstOrNull()?.text
            if (jsonText.isNullOrEmpty()) {
                return@withContext GeminiParseResult(
                    valido = false,
                    transaccion = null,
                    error = "No se recibió respuesta del modelo de IA."
                )
            }

            Log.d("GeminiInterpreter", "Raw Response: $jsonText")

            // Safe parsing by trimming potential markdown blocks
            val cleanedJson = jsonText.trim()
                .removePrefix("```json")
                .removePrefix("```")
                .removeSuffix("```")
                .trim()

            val adapter = RetrofitClient.moshi.adapter(GeminiParseResult::class.java)
            val parsedResult = adapter.fromJson(cleanedJson)

            return@withContext parsedResult ?: GeminiParseResult(
                valido = false,
                transaccion = null,
                error = "Error al deserializar la respuesta del modelo."
            )

        } catch (e: Exception) {
            Log.e("GeminiInterpreter", "Exception occurred: ${e.message}", e)
            return@withContext GeminiParseResult(
                valido = false,
                transaccion = null,
                error = "Error de red o de procesamiento: ${e.localizedMessage ?: e.message}"
            )
        }
    }
}
