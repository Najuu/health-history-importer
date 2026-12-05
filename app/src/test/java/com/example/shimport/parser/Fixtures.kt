package com.example.shimport.parser

import java.io.BufferedReader
import java.io.StringReader
import java.time.ZoneId

/** Small, made-up export files. No real health data. */
object Fixtures {
    val berlin: ZoneId = ZoneId.of("Europe/Berlin")

    fun reader(text: String) = BufferedReader(StringReader(text))

    // Samsung puts a title line above the header; rows often end with a trailing comma.
    val steps = """
        com.samsung.shealth.tracker.pedometer_day_summary,6315006,8
        create_sh_ver,step_count,day_time,deviceuuid,
        ,1000,2026-03-01 00:00:00.000,phone,
        ,1500,2026-03-01 00:00:00.000,all,
        ,800,2026-03-02 00:00:00.000,phone,
        ,0,2026-03-03 00:00:00.000,phone,
        ,500,not-a-date,phone,
    """.trimIndent()

    val sleep = """
        com.samsung.shealth.sleep,6315006,3
        com.samsung.health.sleep.start_time,com.samsung.health.sleep.end_time,com.samsung.health.sleep.time_offset,com.samsung.health.sleep.datauuid
        2026-03-01 22:30:00.000,2026-03-02 06:00:00.000,UTC+0100,uuid-1
        2026-07-01 21:00:00.000,2026-07-02 05:00:00.000,UTC+0200,uuid-2
        2026-07-03 21:00:00.000,2026-07-04 05:00:00.000,,uuid-3
        bad,2026-07-02 05:00:00.000,UTC+0200,uuid-4
        2026-07-05 21:00:00.000,2026-07-05 20:00:00.000,UTC+0200,uuid-5
    """.trimIndent()

    val exercise = """
        com.samsung.shealth.exercise,6315006,10
        com.samsung.health.exercise.start_time,com.samsung.health.exercise.end_time,com.samsung.health.exercise.time_offset,com.samsung.health.exercise.exercise_type,title,com.samsung.health.exercise.datauuid
        2026-03-01 08:00:00.000,2026-03-01 09:00:00.000,UTC+0100,1002,"Morning run, QQparkQQ",ex-1
        2026-03-02 08:00:00.000,2026-03-02 08:30:00.000,UTC+0100,99999,,ex-2
        2026-03-02 08:00:00.000,2026-03-02 08:30:00.000,UTC+0100,99999,,ex-2
    """.trimIndent().replace("QQ", "\"\"") // CSV-escaped quotes

    val weight = """
        com.samsung.health.weight,6315006,5
        start_time,weight,time_offset,datauuid
        1772352000000,63.5,UTC+0100,w-1
        1772352000000,63.5,UTC+0100,w-1
        2026-03-02 07:00:00.000,0,UTC+0100,w-2
        2026-03-03 07:00:00.000,64.1,UTC-0330,w-3
    """.trimIndent()

    val cycles = """
        {"cycleList":[
          {"cycleStartDate":20261113,"cycleEndDate":20261118,"isUserConfirmed":true,"predictedCycleStartDate":20261112,"predictedCycleEndDate":20261117},
          {"cycleStartDate":20260327,"cycleEndDate":20260331,"isUserConfirmed":true,"predictedCycleStartDate":20260326,"predictedCycleEndDate":20260330,"extensionDate":20260331},
          {"cycleStartDate":20261211,"cycleEndDate":20261216,"isUserConfirmed":false,"predictedCycleStartDate":20261211,"predictedCycleEndDate":20261216},
          {"cycleStartDate":20260410,"cycleEndDate":20260405,"isUserConfirmed":true},
          {"cycleStartDate":20260101,"cycleEndDate":20260301,"isUserConfirmed":true}
        ]}
    """.trimIndent()

    val days = """
        {"entryList":[
          {"entrydatekey":20260327,"pStartedToday":1,"flow":1},
          {"entrydatekey":20260328,"flow":2,"symptoms":"x"},
          {"entrydatekey":20260329,"flow":3},
          {"entrydatekey":20260330,"flow":4,"pEndedToday":1},
          {"entrydatekey":20260401,"hadIntercorse":1},
          {"entrydatekey":20260402,"flow":0},
          {"entrydatekey":20261399,"flow":2}
        ]}
    """.trimIndent()
}
