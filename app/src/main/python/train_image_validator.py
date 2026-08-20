"""
Plant/Leaf Image Validator Training Script
===========================================
Trains a lightweight binary CNN (MobileNetV2 transfer learning) that decides whether an
image is a plant/crop image ("plant") or not ("not_plant").

This validator runs BEFORE the 38-class disease model in the Android app. It prevents
unrelated images (people, animals, vehicles, buildings, documents, etc.) from receiving
a misleading disease prediction.

Dataset structure (--dataset_path):
    dataset_path/
        plant/        -> leaf and crop images (positive class)
        not_plant/    -> people, animals, vehicles, buildings, documents, random objects

Usage:
    python train_image_validator.py --dataset_path /path/to/dataset --epochs 10

Output (into --output_dir):
    plant_validator.h5        (Keras model)
    plant_validator.tflite    (TFLite model, Optimize.DEFAULT quantization)
    validator_labels.txt      (class labels, one per line)

Deployment:
    Copy plant_validator.tflite and validator_labels.txt into app/src/main/assets/
    The app expects exactly two labels (e.g. "not_plant" then "plant"); the "plant"
    label is detected by name at runtime.
"""

import argparse
import os
import tensorflow as tf
from tensorflow import keras
from tensorflow.keras import layers
from tensorflow.keras.applications import MobileNetV2
from tensorflow.keras.preprocessing.image import ImageDataGenerator


def create_validator_model(input_shape=(224, 224, 3)):
    base_model = MobileNetV2(
        weights='imagenet',
        include_top=False,
        input_shape=input_shape
    )

    base_model.trainable = False

    model = keras.Sequential([
        base_model,
        layers.GlobalAveragePooling2D(),
        layers.Dropout(0.3),
        layers.Dense(2, activation='softmax')
    ])

    model.compile(
        optimizer=keras.optimizers.Adam(learning_rate=0.001),
        loss='categorical_crossentropy',
        metrics=['accuracy']
    )

    return model, base_model


def train(args):
    print(f"Loading validator dataset from: {args.dataset_path}")

    train_datagen = ImageDataGenerator(
        rescale=1.0 / 255,
        rotation_range=30,
        width_shift_range=0.2,
        height_shift_range=0.2,
        shear_range=0.2,
        zoom_range=0.2,
        horizontal_flip=True,
        fill_mode='nearest',
        validation_split=0.2
    )

    val_datagen = ImageDataGenerator(
        rescale=1.0 / 255,
        validation_split=0.2
    )

    IMG_SIZE = (224, 224)

    train_generator = train_datagen.flow_from_directory(
        args.dataset_path,
        target_size=IMG_SIZE,
        batch_size=args.batch_size,
        class_mode='categorical',
        subset='training',
        shuffle=True
    )

    val_generator = val_datagen.flow_from_directory(
        args.dataset_path,
        target_size=IMG_SIZE,
        batch_size=args.batch_size,
        class_mode='categorical',
        subset='validation',
        shuffle=False
    )

    num_classes = train_generator.num_classes
    if num_classes != 2:
        raise ValueError(
            f"Expected exactly 2 classes (plant, not_plant) but found {num_classes}: "
            f"{list(train_generator.class_indices.keys())}"
        )

    class_names = list(train_generator.class_indices.keys())
    print(f"\nClasses: {class_names}")

    model, base_model = create_validator_model()

    callbacks = [
        keras.callbacks.EarlyStopping(
            monitor='val_accuracy',
            patience=5,
            restore_best_weights=True
        ),
        keras.callbacks.ReduceLROnPlateau(
            monitor='val_loss',
            factor=0.5,
            patience=3,
            min_lr=1e-7
        )
    ]

    print("\n=== Phase 1: Feature Extraction (frozen base) ===")
    model.fit(
        train_generator,
        validation_data=val_generator,
        epochs=args.epochs,
        callbacks=callbacks,
        verbose=1
    )

    print("\n=== Phase 2: Fine-Tuning ===")
    base_model.trainable = True
    for layer in base_model.layers[:100]:
        layer.trainable = False

    model.compile(
        optimizer=keras.optimizers.Adam(learning_rate=1e-5),
        loss='categorical_crossentropy',
        metrics=['accuracy']
    )

    model.fit(
        train_generator,
        validation_data=val_generator,
        epochs=args.fine_tune_epochs,
        callbacks=callbacks,
        verbose=1
    )

    os.makedirs(args.output_dir, exist_ok=True)

    model_path = os.path.join(args.output_dir, 'plant_validator.h5')
    model.save(model_path)
    print(f"Model saved to: {model_path}")

    labels_path = os.path.join(args.output_dir, 'validator_labels.txt')
    with open(labels_path, 'w') as f:
        for name in class_names:
            f.write(name + '\n')
    print(f"Labels saved to: {labels_path}")

    converter = tf.lite.TFLiteConverter.from_keras_model(model)
    converter.optimizations = [tf.lite.Optimize.DEFAULT]
    tflite_model = converter.convert()

    tflite_path = os.path.join(args.output_dir, 'plant_validator.tflite')
    with open(tflite_path, 'wb') as f:
        f.write(tflite_model)
    print(f"TFLite model saved to: {tflite_path}")
    print(f"TFLite model size: {len(tflite_model) / (1024 * 1024):.1f} MB")

    loss, acc = model.evaluate(val_generator)
    print(f"\nValidation Accuracy: {acc * 100:.2f}%")
    print(f"Validation Loss: {loss:.4f}")


if __name__ == '__main__':
    parser = argparse.ArgumentParser(
        description='Train binary plant/not-plant image validator'
    )
    parser.add_argument('--dataset_path', type=str, required=True,
                        help='Path to dataset containing plant/ and not_plant/ folders')
    parser.add_argument('--epochs', type=int, default=10,
                        help='Number of feature extraction epochs')
    parser.add_argument('--fine_tune_epochs', type=int, default=5,
                        help='Number of fine-tuning epochs')
    parser.add_argument('--batch_size', type=int, default=32,
                        help='Batch size')
    parser.add_argument('--output_dir', type=str, default='./validator_output',
                        help='Directory to save outputs')

    args = parser.parse_args()
    train(args)
