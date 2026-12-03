package ru.nto.guestmanagement.mobile.ui.form

import android.content.Context
import android.content.Intent
import android.graphics.Paint
import android.graphics.Rect
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import ru.nto.guestmanagement.mobile.data.ApiResult
import ru.nto.guestmanagement.mobile.data.CreateRequestBody
import ru.nto.guestmanagement.mobile.data.RequestsApi
import ru.nto.guestmanagement.mobile.di.AppContainer
import ru.nto.guestmanagement.mobile.ui.TestIds
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.ResolverStyle

private val formInputTextStyle = TextStyle(color = Color.White, fontSize = 12.sp, lineHeight = 16.sp)

@Composable
fun RequestFormScreen(
    container: AppContainer,
    onBack: () -> Unit,
    onCreated: () -> Unit,
    onSessionExpired: () -> Unit,
) {
    RequestFormContent(container, onBack, onCreated, onSessionExpired, listBehindSheets = false)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RequestFormContent(
    container: AppContainer,
    onBack: () -> Unit,
    onCreated: () -> Unit,
    onSessionExpired: () -> Unit,
    listBehindSheets: Boolean,
) {
    val dateFormat =
        DateTimeFormatter.ofPattern("dd.MM.uuuu").withResolverStyle(ResolverStyle.STRICT)
    val timeFormat = DateTimeFormatter.ofPattern("HH:mm").withResolverStyle(ResolverStyle.STRICT)
    val context = LocalContext.current
    val profilePrefs = remember(context) {
        context.getSharedPreferences("staff_profile", Context.MODE_PRIVATE)
    }
    var fullName by remember { mutableStateOf(profilePrefs.getString("full_name", null).orEmpty()) }
    val scope = rememberCoroutineScope()
    var isRefreshing by remember { mutableStateOf(false) }
    var inputFullName by rememberSaveable { mutableStateOf("") }
    var inputPhone by rememberSaveable { mutableStateOf("") }
    var inputOrganization by rememberSaveable { mutableStateOf("") }
    var inputGoal by rememberSaveable { mutableStateOf("") }
    var inputData by rememberSaveable { mutableStateOf("") }
    var inputStartTime by rememberSaveable { mutableStateOf("") }
    var inputEndTime by rememberSaveable { mutableStateOf("") }
    var submitAttempted by rememberSaveable { mutableStateOf(false) }
    val date = inputData.takeIf { it.length == 10 }
        ?.let { runCatching { LocalDate.parse(it, dateFormat) }.getOrNull() }
    val startTime = runCatching { LocalTime.parse(inputStartTime, timeFormat) }.getOrNull()
    val endTime = runCatching { LocalTime.parse(inputEndTime, timeFormat) }.getOrNull()
    val apiDateTimeFormat = DateTimeFormatter.ofPattern("uuuu-MM-dd'T'HH:mm:ss")
    var isSubmitting by remember { mutableStateOf(false) }
    var showNetworkSheet by remember { mutableStateOf(false) }
    var submitError by remember { mutableStateOf<String?>(null) }
    var serverErrors by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    val editedDuringSubmit = remember { mutableSetOf<String>() }

    fun clearServerError(field: String) {
        serverErrors = serverErrors - field
        if (isSubmitting) editedDuringSubmit.add(field)
    }

    fun submitRequest() {
        if (isSubmitting) return
        submitError = null
        submitAttempted = true
        if (
            inputFullName.trim().length !in 5..150 ||
            !inputPhone.trim().matches(Regex("""\+7[0-9]{10}""")) ||
            inputOrganization.trim().length > 150 ||
            inputGoal.trim().length !in 5..200 ||
            date == null || startTime == null || endTime == null ||
            date.atTime(startTime) < container.timeProvider.now() ||
            endTime <= startTime
        ) {
            return
        }
        val body = CreateRequestBody(
            fullName = inputFullName.trim(),
            phone = inputPhone.trim(),
            organization = inputOrganization.trim().ifEmpty { null },
            purpose = inputGoal.trim(),
            validFrom = date.atTime(startTime).format(apiDateTimeFormat),
            validTo = date.atTime(endTime).format(apiDateTimeFormat),
        )
        editedDuringSubmit.clear()
        isSubmitting = true
        scope.launch {
            try {
                val code = container.session.current() ?: run {
                    onSessionExpired()
                    return@launch
                }
                when (val result = RequestsApi(container.httpClient).create(code, body)) {
                    is ApiResult.Success -> {
                        submitAttempted = false
                        onCreated()
                    }
                    is ApiResult.Conflict -> {
                        submitError = "На это время уже есть заявка для указанного телефона"
                    }
                    is ApiResult.FieldErrors -> serverErrors = result.errors - editedDuringSubmit
                    ApiResult.Unauthorized -> {
                        container.session.clear()
                        profilePrefs.edit().remove("full_name").apply()
                        onSessionExpired()
                    }
                    ApiResult.Network, is ApiResult.Failure -> {
                        if (listBehindSheets) {
                            showNetworkSheet = true
                        } else {
                            submitError = "Нет соединения! Попробуйте ещё раз."
                        }
                    }
                    else -> submitError = "Не удалось отправить заявку. Попробуйте ещё раз."
                }
            } finally {
                isSubmitting = false
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .alpha(if (showNetworkSheet) 0f else 1f)
            .background(Color(0xFF5A6147))
            .navigationBarsPadding()
            .wrapContentSize(Alignment.TopStart)
            .background(Color(0xFF526526))
            .size(width = 412.dp, height = 892.dp),
    ) {
        Spacer(Modifier.height(90.dp))

        Row(
            modifier = Modifier.padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .padding(5.dp)
                    .size(40.dp)
                    .background(Color(0xFF3B4D10), CircleShape),
            )

            Text(
                text = fullName.trim()
                    .split(Regex("\\s+"), limit = 3)
                    .chunked(2)
                    .joinToString("\n") { it.joinToString(" ") },
                modifier = Modifier.weight(1f),
                color = Color.White,
                fontSize = 12.sp,
                lineHeight = 16.sp,
            )

            FormHeaderButton(
                symbol = "↻",
                description = "Обновить",
                enabled = !isRefreshing,
                onClick = {
                    isRefreshing = true
                    scope.launch {
                        try {
                            val code = container.session.current() ?: return@launch
                            when (val result = RequestsApi(container.httpClient).auth(code)) {
                                is ApiResult.Success -> {
                                    fullName = result.value.name
                                    profilePrefs.edit().putString("full_name", fullName).apply()
                                }

                                ApiResult.Unauthorized -> {
                                    container.session.clear()
                                    profilePrefs.edit().remove("full_name").apply()
                                    onSessionExpired()
                                }

                                else -> Unit
                            }
                        } finally {
                            isRefreshing = false
                        }
                    }
                },
            )

            FormHeaderButton(
                symbol = "→",
                description = "Выйти",
                onClick = {
                    scope.launch {
                        val entryPoint = context.packageManager
                            .getLaunchIntentForPackage(context.packageName)
                            ?.component ?: return@launch

                        container.session.clear()
                        profilePrefs.edit().remove("full_name").apply()
                        context.startActivity(Intent.makeRestartActivityTask(entryPoint))
                    }
                },
            )
        }

        Spacer(Modifier.height(32.dp))
        Column(
            modifier = Modifier
                .background(
                    Color(0xFF5A6147),
                    RoundedCornerShape(30.dp),
                )
                .padding(horizontal = 20.dp)
                .width(412.dp)
                .weight(1f),
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .imePadding()
                    .verticalScroll(rememberScrollState()),
            ) {
                Spacer(Modifier.height(20.dp))
                Box(
                    Modifier
                        .width(247.dp)
                        .height(36.dp),
                ) {
                    Text(
                        text = "Создание заявки",
                        style = TextStyle(
                            fontSize = 28.sp,
                            lineHeight = 36.sp,
                            fontWeight = FontWeight(400),
                            color = Color(0xFFFFFFFF),
                        )
                    )
                }

                Spacer(Modifier.height(20.dp))
                Box(
                    Modifier
                        .alpha(0.4f)
                        .width(75.dp)
                        .height(16.dp)
                ) {
                    Text(
                        text = "ФИО",
                        style = TextStyle(
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                            fontWeight = FontWeight(400),
                            color = Color(0xFFFFFFFF),
                        )
                    )
                }
                Spacer(Modifier.height(5.dp))
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically),
                    horizontalAlignment = Alignment.Start,
                )
                {
                    BasicTextField(
                        value = inputFullName,
                        singleLine = true,
                        textStyle = formInputTextStyle,
                        onValueChange = {
                            inputFullName = it
                            clearServerError("fullName")
                        },
                        modifier = Modifier.testTag(TestIds.FORM_FULL_NAME)
                            .width(372.dp)
                            .height(46.dp)
                            .background(
                                color = Color(0xFF3B4D10),
                                shape = RoundedCornerShape(size = 300.dp)
                            )
                            .padding(start = 15.dp, top = 15.dp, end = 15.dp, bottom = 15.dp),
                        decorationBox = { innerTextField ->
                            if (inputFullName.isEmpty()) {
                                Box(
                                    modifier = Modifier
                                        .alpha(0.4f)
                                        .width(71.dp)
                                        .height(16.dp)
                                ) {
                                    Text(
                                        text = "Пиши сюда",
                                        style = TextStyle(
                                            fontSize = 12.sp,
                                            lineHeight = 16.sp,
                                            fontWeight = FontWeight(400),
                                            color = Color(0xFFFFFFFF),
                                        )
                                    )
                                }
                            }
                            innerTextField()
                        }
                    )
                }
                FormFieldError(
                    message = serverErrors["fullName"] ?: "Введите ФИО от 5 до 150 символов".takeIf {
                        submitAttempted && inputFullName.trim().length !in 5..150
                    },
                    tag = TestIds.FORM_ERROR_FULL_NAME,
                )
                Spacer(Modifier.height(20.dp))
                Box(
                    Modifier
                        .alpha(0.4f)
                        .width(75.dp)
                        .height(16.dp)
                ) {
                    Text(
                        text = "Телефон",
                        style = TextStyle(
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                            fontWeight = FontWeight(400),
                            color = Color(0xFFFFFFFF),
                        )
                    )
                }
                Spacer(Modifier.height(5.dp))
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically),
                    horizontalAlignment = Alignment.Start,
                )
                {
                    BasicTextField(
                        value = inputPhone,
                        singleLine = true,
                        textStyle = formInputTextStyle,
                        onValueChange = {
                            inputPhone = it
                            clearServerError("phone")
                        },
                        modifier = Modifier.testTag(TestIds.FORM_PHONE)
                            .width(372.dp)
                            .height(46.dp)
                            .background(
                                color = Color(0xFF3B4D10),
                                shape = RoundedCornerShape(size = 300.dp)
                            )
                            .padding(start = 15.dp, top = 15.dp, end = 15.dp, bottom = 15.dp),
                        decorationBox = { innerTextField ->
                            if (inputPhone.isEmpty()) {
                                Box(
                                    modifier = Modifier
                                        .alpha(0.4f)
                                        .width(71.dp)
                                        .height(16.dp)
                                ) {
                                    Text(
                                        text = "Пиши сюда",
                                        style = TextStyle(
                                            fontSize = 12.sp,
                                            lineHeight = 16.sp,
                                            fontWeight = FontWeight(400),
                                            color = Color(0xFFFFFFFF),
                                        )
                                    )
                                }
                            }
                            innerTextField()
                        }
                    )
                }
                FormFieldError(
                    message = serverErrors["phone"] ?: "Номер должен содержать +7 и 10 цифр после этого".takeIf {
                        submitAttempted && !inputPhone.trim().matches(Regex("""\+7[0-9]{10}"""))
                    },
                    tag = TestIds.FORM_ERROR_PHONE,
                )
                Spacer(Modifier.height(20.dp))
                Box(
                    Modifier
                        .alpha(0.4f)
                        .width(75.dp)
                        .height(16.dp)
                ) {
                    Text(
                        text = "Организация",
                        style = TextStyle(
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                            fontWeight = FontWeight(400),
                            color = Color(0xFFFFFFFF),
                        )
                    )
                }
                Spacer(Modifier.height(5.dp))
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically),
                    horizontalAlignment = Alignment.Start,
                )
                {
                    BasicTextField(
                        value = inputOrganization,
                        singleLine = true,
                        textStyle = formInputTextStyle,
                        onValueChange = {
                            inputOrganization = it
                            clearServerError("organization")
                        },
                        modifier = Modifier.testTag(TestIds.FORM_ORGANIZATION)
                            .width(372.dp)
                            .height(46.dp)
                            .background(
                                color = Color(0xFF3B4D10),
                                shape = RoundedCornerShape(size = 300.dp)
                            )
                            .padding(start = 15.dp, top = 15.dp, end = 15.dp, bottom = 15.dp),
                        decorationBox = { innerTextField ->
                            if (inputOrganization.isEmpty()) {
                                Box(
                                    modifier = Modifier
                                        .alpha(0.4f)
                                        .width(71.dp)
                                        .height(16.dp)
                                ) {
                                    Text(
                                        text = "Пиши сюда",
                                        style = TextStyle(
                                            fontSize = 12.sp,
                                            lineHeight = 16.sp,
                                            fontWeight = FontWeight(400),
                                            color = Color(0xFFFFFFFF),
                                        )
                                    )
                                }
                            }
                            innerTextField()
                        }
                    )
                }
                FormFieldError(
                    message = serverErrors["organization"] ?: "Название организации должно содержать до 150 символов".takeIf {
                        submitAttempted && inputOrganization.trim().length > 150
                    },
                    tag = TestIds.FORM_ERROR_ORGANIZATION,
                )
                Spacer(Modifier.height(20.dp))
                Box(
                    Modifier
                        .alpha(0.4f)
                        .width(75.dp)
                        .height(16.dp)
                ) {
                    Text(
                        text = "Цель",
                        style = TextStyle(
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                            fontWeight = FontWeight(400),
                            color = Color(0xFFFFFFFF),
                        )
                    )
                }
                Spacer(Modifier.height(5.dp))
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically),
                    horizontalAlignment = Alignment.Start,
                )
                {
                    BasicTextField(
                        value = inputGoal,
                        singleLine = true,
                        textStyle = formInputTextStyle,
                        onValueChange = {
                            inputGoal = it
                            clearServerError("purpose")
                        },
                        modifier = Modifier.testTag(TestIds.FORM_PURPOSE)
                            .width(372.dp)
                            .height(46.dp)
                            .background(
                                color = Color(0xFF3B4D10),
                                shape = RoundedCornerShape(size = 300.dp)
                            )
                            .padding(start = 15.dp, top = 15.dp, end = 15.dp, bottom = 15.dp),
                        decorationBox = { innerTextField ->
                            if (inputGoal.isEmpty()) {
                                Box(
                                    modifier = Modifier
                                        .alpha(0.4f)
                                        .width(71.dp)
                                        .height(16.dp)
                                ) {
                                    Text(
                                        text = "Пиши сюда",
                                        style = TextStyle(
                                            fontSize = 12.sp,
                                            lineHeight = 16.sp,
                                            fontWeight = FontWeight(400),
                                            color = Color(0xFFFFFFFF),
                                        )
                                    )
                                }
                            }
                            innerTextField()
                        }
                    )
                }
                FormFieldError(
                    message = serverErrors["purpose"] ?: "Цель должна содержать от 5 до 200 символов".takeIf {
                        submitAttempted && inputGoal.trim().length !in 5..200
                    },
                    tag = TestIds.FORM_ERROR_PURPOSE,
                )
                Spacer(Modifier.height(20.dp))
                Box(
                    Modifier
                        .alpha(0.4f)
                        .fillMaxWidth()
                        .height(16.dp)
                ) {
                    Text(
                        text = "Дата (ДД.ММ.ГГГГ)",
                        style = TextStyle(
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                            fontWeight = FontWeight(400),
                            color = Color(0xFFFFFFFF),
                        )
                    )
                }
                Spacer(Modifier.height(5.dp))
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically),
                    horizontalAlignment = Alignment.Start,
                )
                {
                    BasicTextField(
                        value = inputData,
                        singleLine = true,
                        textStyle = formInputTextStyle,
                        onValueChange = { inputData = it },
                        modifier = Modifier.testTag(TestIds.FORM_DATE)
                            .width(372.dp)
                            .height(46.dp)
                            .background(
                                color = Color(0xFF3B4D10),
                                shape = RoundedCornerShape(size = 300.dp)
                            )
                            .padding(start = 15.dp, top = 15.dp, end = 15.dp, bottom = 15.dp),
                        decorationBox = { innerTextField ->
                            if (inputData.isEmpty()) {
                                Box(
                                    modifier = Modifier
                                        .alpha(0.4f)
                                        .width(71.dp)
                                        .height(16.dp)
                                ) {
                                    Text(
                                        text = "Пиши сюда",
                                        style = TextStyle(
                                            fontSize = 12.sp,
                                            lineHeight = 16.sp,
                                            fontWeight = FontWeight(400),
                                            color = Color(0xFFFFFFFF),
                                        )
                                    )
                                }
                            }
                            innerTextField()
                        }
                    )
                }
                if (submitAttempted && date == null) {
                    Text(
                        "Введите существующую дату в формате ДД.ММ.ГГГГ",
                        modifier = Modifier.testTag(TestIds.FORM_ERROR_DATE),
                        color = Color.White,
                    )
                }
                Spacer(Modifier.height(20.dp))
                Box(
                    Modifier
                        .alpha(0.4f)
                        .fillMaxWidth()
                        .height(16.dp)
                ) {
                    Text(
                        text = "Время (ЧЧ:ММ)",
                        style = TextStyle(
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                            fontWeight = FontWeight(400),
                            color = Color(0xFFFFFFFF),
                        )
                    )
                }
                Spacer(Modifier.height(10.dp))
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically),
                    horizontalAlignment = Alignment.Start,
                )
                {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(20.dp)
                    ) {
                        Column(Modifier.weight(1f)) {
                            BasicTextField(
                                value = inputStartTime,
                                singleLine = true,
                                textStyle = formInputTextStyle,
                                onValueChange = {
                                    inputStartTime = it
                                    clearServerError("validFrom")
                                },
                                modifier = Modifier.testTag(TestIds.FORM_TIME_FROM)
                                    .fillMaxWidth()
                                    .height(46.dp)
                                    .background(
                                        color = Color(0xFF3B4D10),
                                        shape = RoundedCornerShape(size = 300.dp)
                                    )
                                    .padding(
                                        start = 15.dp,
                                        top = 15.dp,
                                        end = 15.dp,
                                        bottom = 15.dp
                                    ),
                                decorationBox = { innerTextField ->
                                    if (inputStartTime.isEmpty()) {
                                        Box(
                                            modifier = Modifier
                                                .alpha(0.4f)
                                                .width(91.dp)
                                                .height(16.dp)
                                        ) {
                                            Text(
                                                text = "Начало визита",
                                                style = TextStyle(
                                                    fontSize = 12.sp,
                                                    lineHeight = 16.sp,
                                                    fontWeight = FontWeight(400),
                                                    color = Color(0xFFFFFFFF),
                                                )
                                            )
                                        }
                                    }
                                    innerTextField()
                                }
                            )
                            FormFieldError(
                                message = serverErrors["validFrom"]
                                    ?: "Введите время ЧЧ:ММ. Начало должно быть не раньше текущего времени".takeIf {
                                        submitAttempted && (startTime == null ||
                                            (date != null && date.atTime(startTime) < container.timeProvider.now()))
                                    },
                                tag = TestIds.FORM_ERROR_VALID_FROM,
                            )
                        }
                        Column(Modifier.weight(1f)) {
                            BasicTextField(
                                value = inputEndTime,
                                singleLine = true,
                                textStyle = formInputTextStyle,
                                onValueChange = {
                                    inputEndTime = it
                                    clearServerError("validTo")
                                },
                                modifier = Modifier.testTag(TestIds.FORM_TIME_TO)
                                    .fillMaxWidth()
                                    .height(46.dp)
                                    .background(
                                        color = Color(0xFF3B4D10),
                                        shape = RoundedCornerShape(size = 300.dp)
                                    )
                                    .padding(
                                        start = 15.dp,
                                        top = 15.dp,
                                        end = 15.dp,
                                        bottom = 15.dp
                                    ),
                                decorationBox = { innerTextField ->
                                    if (inputEndTime.isEmpty()) {
                                        Box(
                                            modifier = Modifier
                                                .alpha(0.4f)
                                                .width(91.dp)
                                                .height(16.dp)
                                        ) {
                                            Text(
                                                text = "Конец визита",
                                                style = TextStyle(
                                                    fontSize = 12.sp,
                                                    lineHeight = 16.sp,
                                                    fontWeight = FontWeight(400),
                                                    color = Color(0xFFFFFFFF),
                                                )
                                            )
                                        }
                                    }
                                    innerTextField()
                                }
                            )
                            FormFieldError(
                                message = serverErrors["validTo"] ?: "Введите время ЧЧ:ММ. Конец должен быть позже начала".takeIf {
                                    submitAttempted && (endTime == null || (startTime != null && endTime <= startTime))
                                },
                                tag = TestIds.FORM_ERROR_VALID_TO,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(38.dp))
                if (isSubmitting == true) {
                    CircularProgressIndicator(
                        modifier = Modifier.testTag(TestIds.FORM_LOADING),
                        color = Color(0xFF3B4D10)
                    )
                }
                Button(
                    onClick = ::submitRequest,
                    enabled = !isSubmitting,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 46.dp)
                        .testTag(TestIds.FORM_SUBMIT),
                    shape = RoundedCornerShape(30.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFFD4EC9D),
                        contentColor = Color(0xFF3B4D10),
                    ),
                ) {
                    Text("Отправить")
                }
                submitError?.let { message ->
                    Text(
                        text = message,
                        modifier = Modifier.padding(top = 8.dp).testTag(TestIds.FORM_ERROR_COMMON),
                        color = Color.White,
                    )
                }
                Spacer(Modifier.height(12.dp))
            }
            Row(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(bottom = 33.dp)
                    .size(width = 206.dp, height = 66.dp)
                    .background(Color(0xFFD4EC9D), RoundedCornerShape(30.dp))
                    .padding(15.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(
                    onClick = onBack,
                    modifier = Modifier
                        .size(width = 64.dp, height = 36.dp)
                        .testTag(TestIds.FORM_BACK),
                    contentPadding = PaddingValues(horizontal = 10.dp),
                ) {
                    Text(
                        "Заявки",
                        color = Color(0xFF5A6147),
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        maxLines = 1,
                    )
                }

                Button(
                    onClick = {},
                    enabled = false,
                    modifier = Modifier.size(width = 102.dp, height = 36.dp),
                    shape = RoundedCornerShape(30.dp),
                    colors = ButtonDefaults.buttonColors(
                        disabledContainerColor = Color(0xFF3B4D10),
                        disabledContentColor = Color.White,
                    ),
                    contentPadding = PaddingValues(horizontal = 10.dp),
                ) {
                    Text("Новая заявка", fontSize = 12.sp, lineHeight = 16.sp, maxLines = 1)
                }
            }
        }
    }

    if (showNetworkSheet) {
        FormNetworkErrorSheet(
            onDismiss = { showNetworkSheet = false },
            onRetry = {
                showNetworkSheet = false
                submitRequest()
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FormSuccessSheet(onDismiss: () -> Unit) {
    ModalBottomSheet(
        sheetMaxWidth = 372.dp,
        sheetState = rememberModalBottomSheetState(
            skipPartiallyExpanded = true
        ),
        onDismissRequest = onDismiss,
        containerColor = Color(0xFFD4EC9D),
        shape = RoundedCornerShape(
            topStart = 30.dp,
            topEnd = 30.dp
        ),
        dragHandle = null,
        contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(542.dp)
                .navigationBarsPadding()
        ) {
            IconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 4.dp)
            ) {
                FormSheetArrow("Закрыть")
            }

            Text(
                text = "Заявка создана!",
                modifier = Modifier.align(Alignment.Center),
                style = TextStyle(
                    fontSize = 28.sp,
                    lineHeight = 36.sp,
                    fontWeight = FontWeight(400),
                    color = Color(0xFF000000),
                    textAlign = TextAlign.Center
                )
            )

            Button(
                onClick = onDismiss,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 25.dp)
                    .width(312.dp)
                    .height(44.dp),
                shape = RoundedCornerShape(30.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF3E482E)
                ),
                contentPadding = PaddingValues(0.dp)
            ) {
                Text(
                    text = "Хорошо!",
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    fontWeight = FontWeight(400),
                    color = Color.White
                )
            }
        }
    }
}

@Composable
private fun FormFieldError(message: String?, tag: String) {
    if (message != null) {
        Text(text = message, modifier = Modifier.testTag(tag), color = Color.White)
    }
}

@Composable
private fun FormHeaderButton(
    symbol: String,
    description: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
) {
    IconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.semantics { contentDescription = description },
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .background(Color(0xFF3B4D10), CircleShape)
                .drawWithCache {
                    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = android.graphics.Color.WHITE
                        textSize = 24.sp.toPx()
                    }
                    val bounds = Rect()
                    paint.getTextBounds(symbol, 0, symbol.length, bounds)
                    onDrawBehind {
                        drawIntoCanvas { canvas ->
                            canvas.nativeCanvas.drawText(
                                symbol,
                                center.x - bounds.exactCenterX(),
                                center.y - bounds.exactCenterY(),
                                paint,
                            )
                        }
                    }
                },
        )
    }
}
