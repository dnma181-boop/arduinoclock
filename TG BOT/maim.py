import asyncio
import logging
from aiogram import Bot, Dispatcher, F
from aiogram.types import Message, CallbackQuery, InlineKeyboardMarkup, InlineKeyboardButton, FSInputFile, InputMediaPhoto
from aiogram.filters import Command

BOT_TOKEN = "8695207310:AAEMlU07e-h_VTB7r2P9pGY_BLhbydrYOmc"

PROJECT_NAME = "умный будильник"
PROJECT_INFO = (
    f"🚀 *{PROJECT_NAME}*\n\n"
    "Это наш учебный проект, разработка умного будильника на esp https://github.com/dnma181-boop/arduinoclock - ссылка на репозиторий  \n"
)

bot = Bot(token=BOT_TOKEN)
dp = Dispatcher()


def get_main_menu():
    keyboard = InlineKeyboardMarkup(inline_keyboard=[
        [InlineKeyboardButton(text="📌 О проекте", callback_data="about_project")],
        [InlineKeyboardButton(text="👥 О создателях", callback_data="about_creators")],
        [InlineKeyboardButton(text="🌐 Наш сайт для управления будильником", url="http://192.168.4.1")]
    ])
    return keyboard

def get_back_menu():
    keyboard = InlineKeyboardMarkup(inline_keyboard=[
        [InlineKeyboardButton(text="🔙 Назад в меню", callback_data="back_to_menu")]
    ])
    return keyboard

@dp.message(Command("start"))
async def cmd_start(message: Message):
    await message.answer(
        f"Привет, {message.from_user.first_name}! 👋\n"
        f"Добро пожаловать в  бот *{PROJECT_NAME}*.\n"
        "Выберите раздел ниже:",
        reply_markup=get_main_menu(),
        parse_mode="Markdown"
    )

@dp.callback_query(F.data == "about_project")
async def cb_about_project(callback: CallbackQuery):
    await callback.message.edit_text(
        PROJECT_INFO,
        reply_markup=get_back_menu(),
        parse_mode="Markdown"
    )
    await callback.answer()

@dp.callback_query(F.data == "about_creators")
async def cb_about_creators(callback: CallbackQuery):

    creators_caption = (
        " *Наши создатели:*\n\n"
        " *Родионов Дмитрий* — CEO\n"
        "Отвечает за архитектуру и backend.\n\n"
        " *Константин Шлома*\n"
        "Отвечает за мобильную разработку."
    )
    
    media = [
        InputMediaPhoto(
            media=FSInputFile("developer1.jpg"),
            caption=creators_caption, 
            parse_mode="Markdown"
        ),
        InputMediaPhoto(
            media=FSInputFile("developer2.jpg") 
        )
    ]
    
    await callback.message.answer_media_group(media=media)
    

    await callback.message.answer("возврат в меню :", reply_markup=get_back_menu())
    
    await callback.message.delete()
    await callback.answer()

@dp.callback_query(F.data == "back_to_menu")
async def cb_back_to_menu(callback: CallbackQuery):
    await callback.message.answer(
        "Главное меню. Выберите раздел:",
        reply_markup=get_main_menu()
    )
    await callback.message.delete()
    await callback.answer()


async def main():
    logging.basicConfig(level=logging.INFO)
    print("Бот запущен ")
    await dp.start_polling(bot)

if __name__ == "__main__":
    asyncio.run(main())