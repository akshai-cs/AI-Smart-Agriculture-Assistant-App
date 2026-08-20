package com.agri.assistant.db

import android.content.ContentValues
import android.content.Context
import com.agri.assistant.model.User

class UserDao(context: Context) {

    private val dbHelper = DatabaseHelper.getInstance(context)

    fun registerUser(user: User): Long {
        val db = dbHelper.writableDatabase
        val values = ContentValues().apply {
            put(DatabaseHelper.COL_USER_NAME, user.name)
            put(DatabaseHelper.COL_USER_PHONE, user.phone)
            put(DatabaseHelper.COL_USER_LOCATION, user.location)
            put(DatabaseHelper.COL_USER_PASSWORD, user.password)
        }
        return db.insert(DatabaseHelper.TABLE_USERS, null, values)
    }

    fun loginUser(phone: String, password: String): User? {
        val db = dbHelper.readableDatabase
        val cursor = db.query(
            DatabaseHelper.TABLE_USERS,
            null,
            "${DatabaseHelper.COL_USER_PHONE} = ? AND ${DatabaseHelper.COL_USER_PASSWORD} = ?",
            arrayOf(phone, password),
            null, null, null
        )
        return if (cursor.moveToFirst()) {
            val user = User(
                id = cursor.getLong(cursor.getColumnIndexOrThrow(DatabaseHelper.COL_USER_ID)),
                name = cursor.getString(cursor.getColumnIndexOrThrow(DatabaseHelper.COL_USER_NAME)),
                phone = cursor.getString(cursor.getColumnIndexOrThrow(DatabaseHelper.COL_USER_PHONE)),
                location = cursor.getString(cursor.getColumnIndexOrThrow(DatabaseHelper.COL_USER_LOCATION)),
                password = cursor.getString(cursor.getColumnIndexOrThrow(DatabaseHelper.COL_USER_PASSWORD))
            )
            cursor.close()
            user
        } else {
            cursor.close()
            null
        }
    }

    fun getUserById(userId: Long): User? {
        val db = dbHelper.readableDatabase
        val cursor = db.query(
            DatabaseHelper.TABLE_USERS,
            null,
            "${DatabaseHelper.COL_USER_ID} = ?",
            arrayOf(userId.toString()),
            null, null, null
        )
        return if (cursor.moveToFirst()) {
            val user = User(
                id = cursor.getLong(cursor.getColumnIndexOrThrow(DatabaseHelper.COL_USER_ID)),
                name = cursor.getString(cursor.getColumnIndexOrThrow(DatabaseHelper.COL_USER_NAME)),
                phone = cursor.getString(cursor.getColumnIndexOrThrow(DatabaseHelper.COL_USER_PHONE)),
                location = cursor.getString(cursor.getColumnIndexOrThrow(DatabaseHelper.COL_USER_LOCATION)),
                password = cursor.getString(cursor.getColumnIndexOrThrow(DatabaseHelper.COL_USER_PASSWORD))
            )
            cursor.close()
            user
        } else {
            cursor.close()
            null
        }
    }

    fun updateUser(user: User): Int {
        val db = dbHelper.writableDatabase
        val values = ContentValues().apply {
            put(DatabaseHelper.COL_USER_NAME, user.name)
            put(DatabaseHelper.COL_USER_PHONE, user.phone)
            put(DatabaseHelper.COL_USER_LOCATION, user.location)
        }
        return db.update(
            DatabaseHelper.TABLE_USERS,
            values,
            "${DatabaseHelper.COL_USER_ID} = ?",
            arrayOf(user.id.toString())
        )
    }

    fun isPhoneRegistered(phone: String): Boolean {
        val db = dbHelper.readableDatabase
        val cursor = db.query(
            DatabaseHelper.TABLE_USERS,
            arrayOf(DatabaseHelper.COL_USER_ID),
            "${DatabaseHelper.COL_USER_PHONE} = ?",
            arrayOf(phone),
            null, null, null
        )
        val exists = cursor.count > 0
        cursor.close()
        return exists
    }
}
